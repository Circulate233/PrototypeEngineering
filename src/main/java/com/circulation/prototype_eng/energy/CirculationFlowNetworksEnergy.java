package com.circulation.prototype_eng.energy;

import com.circulation.circulation_networks.api.API;
import com.circulation.circulation_networks.api.EnergyAmount;
import com.circulation.circulation_networks.api.EnergyAmounts;
import com.circulation.circulation_networks.api.EnergyNumericType;
import com.circulation.circulation_networks.api.HandlerBindingPolicy;
import com.circulation.circulation_networks.api.HandlerInvalidationSink;
import com.circulation.circulation_networks.api.HandlerTickResult;
import com.circulation.circulation_networks.api.IEnergyHandler;
import com.circulation.circulation_networks.api.IEnergyHandlerManager;
import com.circulation.circulation_networks.api.hub.HubMetadata;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import org.jetbrains.annotations.Nullable;

final class CirculationFlowNetworksEnergy implements IEnergyHandlerManager {
    private CirculationFlowNetworksEnergy() {
    }

    static void register() {
        API.registerEnergyHandler(new CirculationFlowNetworksEnergy());
        API.registerParallelWhitelist(EnergyHatchBlockEntity.class);
    }

    @Override
    public boolean isAvailable(TileEntity tile) {
        return tile instanceof EnergyHatchBlockEntity;
    }

    @Override
    public boolean isAvailable(ItemStack stack) {
        return false;
    }

    @Override
    public Class<? extends IEnergyHandler> getEnergyHandlerClass() {
        return HatchHandler.class;
    }

    @Override
    public int getPriority() {
        return 51;
    }

    @Override
    public IEnergyHandler newBlockEntityInstance() {
        return new HatchHandler();
    }

    @Override
    public IEnergyHandler newItemInstance() {
        throw new UnsupportedOperationException("PE energy hatches use block-entity bindings");
    }

    private static final class HatchHandler implements IEnergyHandler.OnDemandCleanCheck {
        private static final HandlerBindingPolicy POLICY = HandlerBindingPolicy.of(
            HandlerBindingPolicy.TickLifecycle.BEGIN_TICK,
            HandlerBindingPolicy.RoleScope.RUNTIME_DYNAMIC,
            HandlerBindingPolicy.MappingScope.NONE,
            HandlerBindingPolicy.PairMatching.NONE
        );

        private @Nullable EnergyHatchBlockEntity hatch;
        private EnergyType role = EnergyType.INVALID;
        private long received;
        private long extracted;

        private static EnergyType roleOf(EnergyHatchBlockEntity hatch) {
            if (hatch.isInvalid()) return EnergyType.INVALID;
            return switch (hatch.mode()) {
                case INPUT -> EnergyType.RECEIVE;
                case OUTPUT -> EnergyType.SEND;
                case MIXED -> EnergyType.STORAGE;
            };
        }

        private static EnergyAmount energyAmount(long amount) {
            return amount == 0 ? EnergyAmounts.ZERO : EnergyAmount.obtain(amount);
        }

        @Override
        public HandlerBindingPolicy bindingPolicy() {
            return POLICY;
        }

        @Override
        public void bindBlockEntity(TileEntity tile, HandlerInvalidationSink invalidationSink) {
            hatch = (EnergyHatchBlockEntity) tile;
            role = roleOf(hatch);
        }

        @Override
        public HandlerTickResult beginServerTick(long epoch) {
            var bound = hatch;
            if (bound == null) throw new IllegalStateException("PE energy handler has no block-entity binding");
            received = 0;
            extracted = 0;
            var nextRole = roleOf(bound);
            if (role == nextRole) return HandlerTickResult.UNCHANGED;
            role = nextRole;
            return HandlerTickResult.STATE_CHANGED;
        }

        @Override
        public void endServerTick(long epoch) {
            throw new UnsupportedOperationException("PE energy handlers use begin-only tick callbacks");
        }

        @Override
        public void unbindBlockEntity() {
            hatch = null;
            role = EnergyType.INVALID;
            received = 0;
            extracted = 0;
        }

        @Override
        public void bindItem(ItemStack stack, @Nullable HubMetadata metadata) {
            throw new UnsupportedOperationException("PE energy hatches use block-entity bindings");
        }

        @Override
        public void unbindItem() {
            throw new UnsupportedOperationException("PE energy hatches use block-entity bindings");
        }

        @Override
        public EnergyType getType(@Nullable HubMetadata metadata) {
            return role;
        }

        @Override
        public EnergyNumericType getNumericType(@Nullable HubMetadata metadata) {
            return EnergyNumericType.LONG;
        }

        @Override
        public boolean hasReadOnlyLimits() {
            return true;
        }

        @Override
        public boolean isClean() {
            return canReceiveLong(null) == 0 && canExtractLong(null) == 0;
        }

        @Override
        public boolean hasUnmetReceiveDemand() {
            return canReceiveLong(null) > 0;
        }

        private @Nullable EnergyBuffer buffer(boolean receive) {
            var bound = hatch;
            if (bound == null || bound.isInvalid()) return null;
            return receive ? bound.inputStorage() : bound.outputStorage();
        }

        @Override
        public long canReceiveLong(@Nullable HubMetadata metadata) {
            var input = buffer(true);
            return input == null ? 0 : input.availableExternal(true, received);
        }

        @Override
        public long canExtractLong(@Nullable HubMetadata metadata) {
            var output = buffer(false);
            return output == null ? 0 : output.availableExternal(false, extracted);
        }

        @Override
        public long receiveLong(long maximum, @Nullable HubMetadata metadata) {
            long amount = NativeEnergyPort.transfer(buffer(true), maximum, true, false, received);
            received += amount;
            return amount;
        }

        @Override
        public long extractLong(long maximum, @Nullable HubMetadata metadata) {
            long amount = NativeEnergyPort.transfer(buffer(false), maximum, false, false, extracted);
            extracted += amount;
            return amount;
        }

        @Override
        public int canReceiveInt(@Nullable HubMetadata metadata) {
            return (int) Math.min(Integer.MAX_VALUE, canReceiveLong(metadata));
        }

        @Override
        public int canExtractInt(@Nullable HubMetadata metadata) {
            return (int) Math.min(Integer.MAX_VALUE, canExtractLong(metadata));
        }

        @Override
        public int receiveInt(int maximum, @Nullable HubMetadata metadata) {
            return (int) receiveLong(maximum, metadata);
        }

        @Override
        public int extractInt(int maximum, @Nullable HubMetadata metadata) {
            return (int) extractLong(maximum, metadata);
        }

        @Override
        public EnergyAmount canReceiveBig(@Nullable HubMetadata metadata) {
            return energyAmount(canReceiveLong(metadata));
        }

        @Override
        public EnergyAmount canExtractBig(@Nullable HubMetadata metadata) {
            return energyAmount(canExtractLong(metadata));
        }

        @Override
        public EnergyAmount receiveBig(EnergyAmount maximum, @Nullable HubMetadata metadata) {
            return energyAmount(receiveLong(maximum.asLongClamped(), metadata));
        }

        @Override
        public EnergyAmount extractBig(EnergyAmount maximum, @Nullable HubMetadata metadata) {
            return energyAmount(extractLong(maximum.asLongClamped(), metadata));
        }

        @Override
        public boolean canReceive(IEnergyHandler sender, @Nullable HubMetadata metadata) {
            return buffer(true) != null;
        }

        @Override
        public boolean canExtract(IEnergyHandler receiver, @Nullable HubMetadata metadata) {
            return buffer(false) != null;
        }
    }
}
