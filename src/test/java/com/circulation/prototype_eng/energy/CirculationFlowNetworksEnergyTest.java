package com.circulation.prototype_eng.energy;

import com.circulation.circulation_networks.api.API;
import com.circulation.circulation_networks.api.EnergyAmount;
import com.circulation.circulation_networks.api.EnergyNumericType;
import com.circulation.circulation_networks.api.HandlerInvalidationSink;
import com.circulation.circulation_networks.api.HandlerTickResult;
import com.circulation.circulation_networks.api.IEnergyHandler.EnergyType;
import com.circulation.circulation_networks.energy.manager.FEHandlerManager;
import com.circulation.prototype_eng.api.storage.HatchMode;
import com.circulation.prototype_eng.api.storage.HatchTier;
import com.circulation.prototype_eng.api.storage.ResourceTransactions;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CirculationFlowNetworksEnergyTest {
    private static final HandlerInvalidationSink SINK = new HandlerInvalidationSink() {
        @Override
        public void invalidate() {
        }

        @Override
        public void backendChanged() {
        }

        @Override
        public void suspendUntilRebind() {
        }
    };

    @BeforeAll
    static void registerHandlers() {
        API.registerEnergyHandler(new FEHandlerManager());
        CirculationFlowNetworksEnergy.register();
    }

    private static long read(EnergyAmount amount) {
        try {
            return amount.asLongExact();
        } finally {
            amount.recycle();
        }
    }

    @Test
    void nativeHandlerTakesPriorityAndTransfersLongAmountsWithoutReadingFeCapabilities() {
        var hatch = new EnergyHatchBlockEntity(HatchMode.MIXED, HatchTier.LV10) {
            @Override
            public <T> @Nullable T getCapability(@NotNull Capability<T> capability, @Nullable EnumFacing side) {
                throw new AssertionError("The native route must not query a capability adapter");
            }
        };
        var manager = Objects.requireNonNull(API.getEnergyManager(hatch));
        assertInstanceOf(CirculationFlowNetworksEnergy.class, manager);
        var handler = manager.newBlockEntityInstance();
        var input = Objects.requireNonNull(hatch.inputStorage());
        var output = Objects.requireNonNull(hatch.outputStorage());
        long firstTransfer = (long) Integer.MAX_VALUE + 20;
        long rate = firstTransfer + 40;
        input.setTransferLimits(rate, 0);
        output.setTransferLimits(0, rate);
        output.restore(firstTransfer + 50);
        var hold = Objects.requireNonNull(output.reserveExtractEnergy(output.energySnapshot(), 30).reservation());
        try {
            handler.bindBlockEntity(hatch, SINK);
            handler.beginServerTick(1);
            assertEquals(EnergyType.STORAGE, handler.getType(null));
            assertEquals(EnergyNumericType.LONG, handler.getNumericType(null));
            assertTrue(handler.hasReadOnlyLimits());
            assertFalse(handler.isClean());
            assertEquals(rate, handler.canReceiveLong(null));
            assertEquals(firstTransfer + 20, handler.canExtractLong(null));
            assertEquals(Integer.MAX_VALUE, handler.canReceiveInt(null));
            assertEquals(Integer.MAX_VALUE, handler.canExtractInt(null));
            assertEquals(0, input.storedEnergy());
            assertEquals(firstTransfer, handler.receiveLong(firstTransfer, null));
            assertEquals(firstTransfer, handler.extractLong(firstTransfer, null));
            assertEquals(40, handler.receiveInt(100, null));
            assertEquals(20, handler.extractInt(100, null));
            assertTrue(handler.isClean());
            assertFalse(handler.hasUnmetReceiveDemand());
            assertEquals(rate, input.storedEnergy());
            assertEquals(30, output.storedEnergy());

            handler.beginServerTick(2);
            assertFalse(handler.isClean());
            assertEquals(rate, handler.canReceiveLong(null));
            assertEquals(0, handler.canExtractLong(null));
        } finally {
            handler.unbindBlockEntity();
            ResourceTransactions.rollback(List.of(hold));
        }
    }

    @Test
    void readOnlyPreparationRechecksReservationsAndOtherSuppliersAtSettlement() {
        var hatch = new EnergyHatchBlockEntity(HatchMode.MIXED, HatchTier.LV1);
        var handler = Objects.requireNonNull(API.getEnergyManager(hatch)).newBlockEntityInstance();
        var input = Objects.requireNonNull(hatch.inputStorage());
        var output = Objects.requireNonNull(hatch.outputStorage());
        input.setTransferLimits(100, 0);
        output.setTransferLimits(0, 100);
        input.restore(input.capacity() - 70);
        output.restore(60);
        handler.bindBlockEntity(hatch, SINK);
        handler.beginServerTick(1);
        var maximum = EnergyAmount.obtain(BigInteger.ONE.shiftLeft(64));
        var hold = Objects.requireNonNull(input.reserveReceiveEnergy(input.energySnapshot(), 20).reservation());
        try {
            var before = input.energySnapshot();
            assertEquals(50, read(handler.canReceiveBig(null)));
            assertEquals(60, read(handler.canExtractBig(null)));
            assertTrue(handler.hasUnmetReceiveDemand());
            assertEquals(before, input.energySnapshot());
            input.setTransferLimits(30, 0);
            assertEquals(30, read(handler.receiveBig(maximum, null)));
            assertEquals(0, handler.receiveLong(40, null));
            handler.beginServerTick(2);
            assertEquals(20, handler.canReceiveLong(null));
            assertEquals(20, hatch.receiveEnergy(20, false));
            assertFalse(handler.hasUnmetReceiveDemand());
            assertFalse(handler.isClean());
            assertEquals(60, read(handler.extractBig(maximum, null)));
            assertTrue(handler.isClean());
            assertEquals(BigInteger.ONE.shiftLeft(64), maximum.asBigInteger());
        } finally {
            handler.unbindBlockEntity();
            maximum.recycle();
            ResourceTransactions.rollback(List.of(hold));
        }
    }

    @Test
    void parallelPreparationSkipsBusyBalanceWithoutBlockingTheOtherDirection() throws Exception {
        var hatch = new EnergyHatchBlockEntity(HatchMode.MIXED, HatchTier.LV1);
        var handler = Objects.requireNonNull(API.getEnergyManager(hatch)).newBlockEntityInstance();
        var input = Objects.requireNonNull(hatch.inputStorage());
        Objects.requireNonNull(hatch.outputStorage()).restore(10);
        handler.bindBlockEntity(hatch, SINK);
        try {
            input.context().lock();
            try {
                CompletableFuture.runAsync(() -> {
                    handler.beginServerTick(1);
                    assertFalse(handler.isClean());
                    assertEquals(0, handler.canReceiveLong(null));
                    assertEquals(10, handler.canExtractLong(null));
                }).get(5, TimeUnit.SECONDS);
            } finally {
                input.context().unlock();
            }
            assertEquals(10, handler.extractLong(10, null));
            handler.beginServerTick(2);
            assertTrue(handler.hasUnmetReceiveDemand());
        } finally {
            handler.unbindBlockEntity();
        }
    }

    @Test
    void directionAndInvalidationControlParticipation() {
        var input = new EnergyHatchBlockEntity(HatchMode.INPUT, HatchTier.LV1);
        var output = new EnergyHatchBlockEntity(HatchMode.OUTPUT, HatchTier.LV1);
        var manager = Objects.requireNonNull(API.getEnergyManager(input));
        var handler = manager.newBlockEntityInstance();
        try {
            handler.bindBlockEntity(input, SINK);
            handler.beginServerTick(1);
            assertEquals(EnergyType.RECEIVE, handler.getType(null));
            assertEquals(10, handler.receiveLong(10, null));
            assertEquals(0, handler.extractLong(10, null));
            input.invalidate();
            assertEquals(0, handler.receiveLong(10, null));
            assertEquals(HandlerTickResult.STATE_CHANGED, handler.beginServerTick(2));
            assertEquals(EnergyType.INVALID, handler.getType(null));
            handler.unbindBlockEntity();

            Objects.requireNonNull(output.outputStorage()).restore(20);
            handler.bindBlockEntity(output, SINK);
            handler.beginServerTick(3);
            assertEquals(EnergyType.SEND, handler.getType(null));
            assertEquals(0, handler.receiveLong(10, null));
            assertEquals(10, handler.extractLong(10, null));
        } finally {
            handler.unbindBlockEntity();
        }
    }
}
