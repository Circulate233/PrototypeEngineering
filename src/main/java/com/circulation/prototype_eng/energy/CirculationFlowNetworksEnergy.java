package com.circulation.prototype_eng.energy;

import com.circulation.circulation_networks.api.API;
import com.circulation.circulation_networks.api.EnergyAmount;
import com.circulation.circulation_networks.api.EnergyAmounts;
import com.circulation.circulation_networks.api.HandlerTickResult;
import com.circulation.circulation_networks.api.IEnergyHandler;
import com.circulation.circulation_networks.api.IEnergyHandlerManager;
import com.circulation.circulation_networks.manager.HandlerBindingPolicy;
import com.circulation.circulation_networks.manager.HandlerInvalidationSink;
import com.circulation.circulation_networks.network.nodes.HubNode;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import org.jetbrains.annotations.Nullable;

final class CirculationFlowNetworksEnergy implements IEnergyHandlerManager {
    private CirculationFlowNetworksEnergy() {
    }

    static void register() {
        API.registerEnergyHandler(new CirculationFlowNetworksEnergy());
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

    private static final class HatchHandler implements IEnergyHandler {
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
        public void bindItem(ItemStack stack, HubNode.@Nullable HubMetadata metadata) {
            throw new UnsupportedOperationException("PE energy hatches use block-entity bindings");
        }

        @Override
        public void unbindItem() {
            throw new UnsupportedOperationException("PE energy hatches use block-entity bindings");
        }

        @Override
        public EnergyType getType(HubNode.@Nullable HubMetadata metadata) {
            return role;
        }

        @Override
        public EnergyAmount receiveEnergy(EnergyAmount maximum, HubNode.@Nullable HubMetadata metadata) {
            long amount = transfer(maximum.asLongClamped(), true, false);
            received += amount;
            return energyAmount(amount);
        }

        @Override
        public EnergyAmount extractEnergy(EnergyAmount maximum, HubNode.@Nullable HubMetadata metadata) {
            long amount = transfer(maximum.asLongClamped(), false, false);
            extracted += amount;
            return energyAmount(amount);
        }

        @Override
        public EnergyAmount canReceiveValue(HubNode.@Nullable HubMetadata metadata) {
            return energyAmount(transfer(Long.MAX_VALUE, true, true));
        }

        @Override
        public EnergyAmount canExtractValue(HubNode.@Nullable HubMetadata metadata) {
            return energyAmount(transfer(Long.MAX_VALUE, false, true));
        }

        @Override
        public boolean canReceive(IEnergyHandler sender, HubNode.@Nullable HubMetadata metadata) {
            return transfer(Long.MAX_VALUE, true, true) > 0;
        }

        @Override
        public boolean canExtract(IEnergyHandler receiver, HubNode.@Nullable HubMetadata metadata) {
            return transfer(Long.MAX_VALUE, false, true) > 0;
        }

        private long transfer(long requested, boolean receive, boolean simulate) {
            var bound = hatch;
            if (bound == null || bound.isInvalid()) return 0;
            var buffer = receive ? bound.inputStorage() : bound.outputStorage();
            if (buffer == null) return 0;
            long remaining = receive ? buffer.externalReceiveLimit() - received : buffer.externalExtractLimit() - extracted;
            return NativeEnergyPort.transfer(buffer, Math.min(requested, remaining), receive, simulate);
        }
    }
}
