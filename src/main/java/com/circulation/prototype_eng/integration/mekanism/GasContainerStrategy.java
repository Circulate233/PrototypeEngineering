package com.circulation.prototype_eng.integration.mekanism;

import ae2.api.behaviors.ContainerItemStrategy;
import ae2.api.config.Actionable;
import ae2.api.stacks.GenericStack;
import mekanism.api.gas.GasStack;
import mekanism.api.gas.IGasItem;
import mekanism.common.capabilities.Capabilities;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import org.jetbrains.annotations.Nullable;

@SuppressWarnings({"deprecation", "UnstableApiUsage"})
final class GasContainerStrategy implements ContainerItemStrategy<GasKey, GasContainerStrategy.Context> {
    private static boolean supports(ItemStack stack) {
        return !stack.isEmpty() && (stack.getItem() instanceof IGasItem
            || stack.hasCapability(Capabilities.GAS_HANDLER_CAPABILITY, null));
    }

    private static long transfer(Context context, GasKey key, long amount, Actionable mode, boolean insert) {
        if (amount <= 0) return 0;
        ItemStack original = context.stack();
        if (original.isEmpty()) return 0;
        ItemStack single = original.copy();
        single.setCount(1);
        // AE uses the carried simulation to query how much of one container can change.
        int limit = mode == Actionable.SIMULATE && context.slot() == -1 ? Integer.MAX_VALUE : GasKey.nativeAmount(amount);
        int moved;
        if (single.getItem() instanceof IGasItem item) {
            if (insert) {
                moved = item.canReceiveGas(single, key.gas()) ? item.addGas(single, key.stack(limit)) : 0;
            } else {
                var stored = item.getGas(single);
                if (stored == null || stored.getGas() != key.gas() || !item.canProvideGas(single, key.gas())) return 0;
                moved = matchingAmount(item.removeGas(single, limit), key);
            }
        } else {
            var handler = single.getCapability(Capabilities.GAS_HANDLER_CAPABILITY, null);
            if (handler == null) return 0;
            if (insert) {
                moved = handler.canReceiveGas(null, key.gas()) ? handler.receiveGas(null, key.stack(limit), true) : 0;
            } else {
                if (!handler.canDrawGas(null, key.gas())) return 0;
                moved = matchingAmount(handler.drawGas(null, limit, true), key);
            }
        }
        if (moved < 0 || moved > limit)
            throw new IllegalStateException("Gas container returned an invalid transfer amount: " + moved);
        if (moved > 0 && mode == Actionable.MODULATE) context.replaceOne(original, single);
        return moved;
    }

    private static int matchingAmount(@Nullable GasStack extracted, GasKey key) {
        return extracted != null && extracted.getGas() == key.gas() ? extracted.amount : 0;
    }

    @Override
    public @Nullable GenericStack getContainedStack(ItemStack stack) {
        if (stack.isEmpty()) return null;
        if (stack.getItem() instanceof IGasItem item) return GasKey.toGeneric(item.getGas(stack));
        var handler = stack.getCapability(Capabilities.GAS_HANDLER_CAPABILITY, null);
        return handler == null ? null : GasKey.toGeneric(handler.drawGas(null, Integer.MAX_VALUE, false));
    }

    @Override
    public @Nullable Context findCarriedContext(EntityPlayer player, Container container) {
        return supports(player.inventory.getItemStack()) ? new Context(player, -1) : null;
    }

    @Override
    public @Nullable Context findPlayerSlotContext(EntityPlayer player, int slot) {
        return supports(player.inventory.getStackInSlot(slot)) ? new Context(player, slot) : null;
    }

    @Override
    public long extract(Context context, GasKey key, long amount, Actionable mode) {
        return transfer(context, key, amount, mode, false);
    }

    @Override
    public long insert(Context context, GasKey key, long amount, Actionable mode) {
        return transfer(context, key, amount, mode, true);
    }

    @Override
    public void playFillSound(EntityPlayer player, GasKey key) {
        player.playSound(SoundEvents.ITEM_BUCKET_FILL, 1, 1);
    }

    @Override
    public void playEmptySound(EntityPlayer player, GasKey key) {
        player.playSound(SoundEvents.ITEM_BUCKET_EMPTY, 1, 1);
    }

    @Override
    public @Nullable GenericStack getExtractableContent(Context context) {
        return getContainedStack(context.stack());
    }

    record Context(EntityPlayer player, int slot) {
        ItemStack stack() {
            return slot == -1 ? player.inventory.getItemStack() : player.inventory.getStackInSlot(slot);
        }

        void replaceOne(ItemStack original, ItemStack changed) {
            if (original.getCount() == 1) {
                if (slot == -1) player.inventory.setItemStack(changed);
                else player.inventory.setInventorySlotContents(slot, changed);
                return;
            }
            original.shrink(1);
            if (!player.inventory.addItemStackToInventory(changed) && !changed.isEmpty())
                player.dropItem(changed, false);
        }
    }
}
