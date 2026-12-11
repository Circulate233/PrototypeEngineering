package com.circulation.prototype_eng.integration.mekanism;

import ae2.api.behaviors.GenericInternalInventory;
import ae2.api.config.Actionable;
import mekanism.api.gas.Gas;
import mekanism.api.gas.GasStack;
import mekanism.api.gas.GasTankInfo;
import mekanism.api.gas.IGasHandler;
import net.minecraft.util.EnumFacing;
import org.jetbrains.annotations.Nullable;

import javax.annotation.Nonnull;

record GasInventoryAdapter(GenericInternalInventory inventory) implements IGasHandler {
    @Override
    public int receiveGas(EnumFacing side, GasStack stack, boolean execute) {
        GasKey key = GasKey.of(stack);
        if (key == null || !inventory.canInsert()) return 0;
        var mode = Actionable.ofSimulate(!execute);
        int remaining = stack.amount;
        if (execute) inventory.beginBatch();
        try {
            for (int slot = 0, size = inventory.size(); slot < size && remaining > 0; slot++) {
                remaining -= (int) inventory.insert(slot, key, remaining, mode);
            }
        } finally {
            if (execute) inventory.endBatch();
        }
        return stack.amount - remaining;
    }

    @Override
    public @Nullable GasStack drawGas(EnumFacing side, int amount, boolean execute) {
        if (amount <= 0 || !inventory.canExtract()) return null;
        var mode = Actionable.ofSimulate(!execute);
        int remaining = amount;
        GasKey selected = null;
        if (execute) inventory.beginBatch();
        try {
            for (int slot = 0, size = inventory.size(); slot < size && remaining > 0; slot++) {
                if (!(inventory.getKey(slot) instanceof GasKey key) || selected != null && !selected.equals(key))
                    continue;
                long extracted = inventory.extract(slot, key, remaining, mode);
                if (extracted > 0) {
                    selected = key;
                    remaining -= (int) extracted;
                }
            }
        } finally {
            if (execute) inventory.endBatch();
        }
        return selected == null ? null : selected.stack(amount - remaining);
    }

    @Override
    public boolean canReceiveGas(EnumFacing side, @Nullable Gas gas) {
        if (gas == null || !inventory.canInsert()) return false;
        var key = new GasKey(gas);
        for (int slot = 0, size = inventory.size(); slot < size; slot++) {
            if (inventory.isAllowedIn(slot, key)) return true;
        }
        return false;
    }

    @Override
    public boolean canDrawGas(EnumFacing side, @Nullable Gas gas) {
        if (!inventory.canExtract()) return false;
        for (int slot = 0, size = inventory.size(); slot < size; slot++) {
            if (inventory.getKey(slot) instanceof GasKey key && (gas == null || key.gas() == gas)
                && inventory.extract(slot, key, 1, Actionable.SIMULATE) > 0) return true;
        }
        return false;
    }

    @Override
    @Nonnull
    @SuppressWarnings("deprecation")
    public GasTankInfo[] getTankInfo() {
        if (!inventory.isSupportedType(GasKey.TYPE)) return NONE;
        GasTankInfo[] tanks = new GasTankInfo[inventory.size()];
        for (int slot = 0; slot < tanks.length; slot++) tanks[slot] = new Slot(inventory, slot);
        return tanks;
    }

    private record Slot(GenericInternalInventory inventory, int slot) implements GasTankInfo {
        @Override
        public @Nullable GasStack getGas() {
            var stack = inventory.getStack(slot);
            return stack != null && stack.what() instanceof GasKey key ? key.stack(stack.amount()) : null;
        }

        @Override
        public int getStored() {
            var stack = inventory.getStack(slot);
            return stack != null && stack.what() instanceof GasKey ? GasKey.nativeAmount(stack.amount()) : 0;
        }

        @Override
        public int getMaxGas() {
            return GasKey.nativeAmount(inventory.getCapacity(GasKey.TYPE));
        }
    }
}
