package com.circulation.prototype_eng.energy;

import com.circulation.circulation_networks.api.EnergyAmount;
import com.circulation.circulation_networks.api.HandlerTickResult;
import com.circulation.circulation_networks.api.IEnergyHandler.EnergyType;
import com.circulation.circulation_networks.energy.manager.FEHandlerManager;
import com.circulation.circulation_networks.manager.HandlerInvalidationSink;
import com.circulation.circulation_networks.registry.RegistryEnergyHandler;
import com.circulation.prototype_eng.api.storage.HatchMode;
import com.circulation.prototype_eng.api.storage.HatchTier;
import com.circulation.prototype_eng.api.storage.ResourceTransactions;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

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
        RegistryEnergyHandler.registerEnergyHandler(new FEHandlerManager());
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
        var manager = Objects.requireNonNull(RegistryEnergyHandler.getEnergyManager(hatch));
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
        var maximum = EnergyAmount.obtain(firstTransfer);
        try {
            handler.bindBlockEntity(hatch, SINK);
            handler.beginServerTick(1);
            assertEquals(EnergyType.STORAGE, handler.getType(null));
            assertEquals(rate, read(handler.canReceiveValue(null)));
            assertEquals(firstTransfer + 20, read(handler.canExtractValue(null)));
            assertEquals(0, input.storedEnergy());
            assertEquals(firstTransfer, read(handler.receiveEnergy(maximum, null)));
            assertEquals(firstTransfer, read(handler.extractEnergy(maximum, null)));
            assertEquals(40, read(handler.receiveEnergy(maximum, null)));
            assertEquals(20, read(handler.extractEnergy(maximum, null)));
            assertEquals(0, read(handler.canReceiveValue(null)));
            assertEquals(0, read(handler.canExtractValue(null)));
            assertEquals(rate, input.storedEnergy());
            assertEquals(30, output.storedEnergy());

            handler.beginServerTick(2);
            assertEquals(rate, read(handler.canReceiveValue(null)));
            assertEquals(0, read(handler.canExtractValue(null)));
        } finally {
            handler.unbindBlockEntity();
            maximum.recycle();
            ResourceTransactions.rollback(List.of(hold));
        }
    }

    @Test
    void directionAndInvalidationControlParticipation() {
        var input = new EnergyHatchBlockEntity(HatchMode.INPUT, HatchTier.LV1);
        var output = new EnergyHatchBlockEntity(HatchMode.OUTPUT, HatchTier.LV1);
        var manager = Objects.requireNonNull(RegistryEnergyHandler.getEnergyManager(input));
        var handler = manager.newBlockEntityInstance();
        var amount = EnergyAmount.obtain(10);
        try {
            handler.bindBlockEntity(input, SINK);
            handler.beginServerTick(1);
            assertEquals(EnergyType.RECEIVE, handler.getType(null));
            assertEquals(10, read(handler.receiveEnergy(amount, null)));
            assertEquals(0, read(handler.extractEnergy(amount, null)));
            input.invalidate();
            assertEquals(0, read(handler.receiveEnergy(amount, null)));
            assertEquals(HandlerTickResult.STATE_CHANGED, handler.beginServerTick(2));
            assertEquals(EnergyType.INVALID, handler.getType(null));
            handler.unbindBlockEntity();

            Objects.requireNonNull(output.outputStorage()).restore(20);
            handler.bindBlockEntity(output, SINK);
            handler.beginServerTick(3);
            assertEquals(EnergyType.SEND, handler.getType(null));
            assertEquals(0, read(handler.receiveEnergy(amount, null)));
            assertEquals(10, read(handler.extractEnergy(amount, null)));
        } finally {
            handler.unbindBlockEntity();
            amount.recycle();
        }
    }
}
