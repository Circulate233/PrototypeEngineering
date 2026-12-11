package com.circulation.prototype_eng.integration.mekanism;

import ae2.api.behaviors.ExternalStorageStrategy;
import ae2.api.behaviors.StackExportStrategy;
import ae2.api.behaviors.StackImportStrategy;
import ae2.api.behaviors.StackTransferContext;
import ae2.api.config.Actionable;
import ae2.api.networking.security.IActionSource;
import ae2.api.stacks.AEKey;
import ae2.api.stacks.KeyCounter;
import ae2.api.storage.MEStorage;
import ae2.api.storage.StorageHelper;
import ae2.core.localization.GuiText;
import com.circulation.prototype_eng.PrototypeEngineering;
import mekanism.api.gas.GasStack;
import mekanism.api.gas.IGasHandler;
import mekanism.common.capabilities.Capabilities;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.WorldServer;
import org.jetbrains.annotations.Nullable;

@SuppressWarnings("UnstableApiUsage")
record GasWorldBehaviors(WorldServer world, BlockPos target, EnumFacing side)
    implements StackImportStrategy, StackExportStrategy, ExternalStorageStrategy {
    private static @Nullable GasStack draw(IGasHandler handler, EnumFacing side, GasKey key, long amount, Actionable mode) {
        if (amount <= 0 || !handler.canDrawGas(side, key.gas())) return null;
        var simulated = handler.drawGas(side, GasKey.nativeAmount(amount), false);
        if (simulated == null || simulated.amount <= 0 || simulated.getGas() != key.gas()) return null;
        if (mode == Actionable.SIMULATE) return simulated;
        var extracted = handler.drawGas(side, simulated.amount, true);
        if (extracted == null || extracted.amount <= 0) return null;
        if (extracted.getGas() == key.gas()) return extracted;
        returnGas(handler, side, extracted);
        return null;
    }

    private static void returnGas(IGasHandler handler, EnumFacing side, GasStack gas) {
        int restored = handler.receiveGas(side, gas, true);
        if (restored != gas.amount) {
            PrototypeEngineering.LOGGER.error("Mekanism handler could not restore {} mB of {} after gas extraction", gas.amount - restored, gas.getGas());
        }
    }

    private @Nullable IGasHandler handler() {
        if (!world.isBlockLoaded(target)) return null;
        var tile = world.getTileEntity(target);
        return tile == null ? null : tile.getCapability(Capabilities.GAS_HANDLER_CAPABILITY, side);
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean transfer(StackTransferContext context) {
        if (!context.hasOperationsLeft() || !context.isKeyTypeEnabled(GasKey.TYPE)) return false;
        var handler = handler();
        if (handler == null) return false;
        MEStorage network = context.getInternalStorage().getInventory();
        IActionSource source = context.getActionSource();
        int perOperation = GasKey.TYPE.getAmountPerOperation();
        for (var tank : handler.getTankInfo()) {
            if (!context.hasOperationsLeft()) break;
            if (tank == null) continue;
            var key = GasKey.of(tank.getGas());
            if (key == null || context.isInFilter(key) == context.isInverted()) continue;
            long budget = (long) context.getOperationsRemaining() * perOperation;
            long accepted = network.insert(key, budget, Actionable.SIMULATE, source);
            var extracted = draw(handler, side, key, accepted, Actionable.MODULATE);
            if (extracted == null) continue;
            long moved = network.insert(key, extracted.amount, Actionable.MODULATE, source);
            if (moved < extracted.amount) returnGas(handler, side, key.stack(extracted.amount - moved));
            if (moved > 0) context.reduceOperationsRemaining(Math.max(1, moved / perOperation));
        }
        return context.hasDoneWork();
    }

    @Override
    public long transfer(StackTransferContext context, AEKey what, long amount) {
        if (!(what instanceof GasKey key) || amount <= 0) return 0;
        var handler = handler();
        if (handler == null) return 0;
        var network = context.getInternalStorage().getInventory();
        var source = context.getActionSource();
        var energy = context.getEnergySource();
        long stored = StorageHelper.poweredExtraction(energy, network, key, GasKey.nativeAmount(amount), source, Actionable.SIMULATE);
        if (stored == 0) return 0;
        int accepted = handler.receiveGas(side, key.stack(stored), false);
        if (accepted <= 0) return 0;
        long extracted = StorageHelper.poweredExtraction(energy, network, key, accepted, source, Actionable.MODULATE);
        if (extracted == 0) return 0;
        int moved = handler.receiveGas(side, key.stack(extracted), true);
        if (moved < extracted) {
            long outstanding = extracted - moved;
            long restored = network.insert(key, outstanding, Actionable.MODULATE, source);
            if (restored != outstanding) {
                PrototypeEngineering.LOGGER.error("ME network could not restore {} mB of {} after gas export", outstanding - restored, key);
            }
        }
        return moved;
    }

    @Override
    public long push(AEKey what, long amount, Actionable mode) {
        if (!(what instanceof GasKey key) || amount <= 0) return 0;
        var handler = handler();
        return handler == null ? 0 : handler.receiveGas(side, key.stack(amount), mode == Actionable.MODULATE);
    }

    @Override
    public @Nullable MEStorage createWrapper(boolean extractableOnly, Runnable changeListener) {
        var handler = handler();
        return handler == null ? null : new Facade(handler, side, extractableOnly, changeListener);
    }

    private record Facade(IGasHandler handler, EnumFacing side, boolean extractableOnly,
                          Runnable changeListener) implements MEStorage {
        @Override
        public long insert(AEKey what, long amount, Actionable mode, IActionSource source) {
            if (!(what instanceof GasKey key) || amount <= 0) return 0;
            int moved = handler.receiveGas(side, key.stack(amount), mode == Actionable.MODULATE);
            if (moved > 0 && mode == Actionable.MODULATE) changeListener.run();
            return moved;
        }

        @Override
        public long extract(AEKey what, long amount, Actionable mode, IActionSource source) {
            if (!(what instanceof GasKey key)) return 0;
            var extracted = draw(handler, side, key, amount, mode);
            if (extracted == null) return 0;
            if (mode == Actionable.MODULATE) changeListener.run();
            return extracted.amount;
        }

        @Override
        @SuppressWarnings("deprecation")
        public void getAvailableStacks(KeyCounter out) {
            for (var tank : handler.getTankInfo()) {
                if (tank == null) continue;
                var stack = tank.getGas();
                var key = GasKey.of(stack);
                if (key != null && (!extractableOnly || handler.canDrawGas(side, key.gas())))
                    out.add(key, stack.amount);
            }
        }

        @Override
        public ITextComponent getDescription() {
            return new TextComponentTranslation(GuiText.ExternalStorage.getTranslationKey(), GasKey.TYPE.getDescription());
        }
    }
}
