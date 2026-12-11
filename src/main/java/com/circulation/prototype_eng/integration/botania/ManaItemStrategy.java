package com.circulation.prototype_eng.integration.botania;

import ae2.api.behaviors.ContainerItemStrategy;
import ae2.api.config.Actionable;
import ae2.api.stacks.GenericStack;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import vazkii.botania.api.mana.IManaItem;
import vazkii.botania.common.core.handler.ModSounds;

@SuppressWarnings("UnstableApiUsage") // AE's handler for held resource containers.
final class ManaItemStrategy implements ContainerItemStrategy<ManaKey, ManaItemStrategy.ManaItem> {
    private static @Nullable ManaItem find(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof IManaItem item ? new ManaItem(stack, item) : null;
    }

    @Override
    public @Nullable GenericStack getContainedStack(ItemStack stack) {
        if (stack.isEmpty() || !(stack.getItem() instanceof IManaItem item)) return null;
        int amount = item.getMana(stack);
        return amount > 0 ? new GenericStack(ManaKey.INSTANCE, amount) : null;
    }

    @Override
    public @Nullable ManaItem findCarriedContext(EntityPlayer player, Container container) {
        return find(player.inventory.getItemStack());
    }

    @Override
    public @Nullable ManaItem findPlayerSlotContext(EntityPlayer player, int slot) {
        return find(player.inventory.getStackInSlot(slot));
    }

    @Override
    public long extract(ManaItem target, ManaKey key, long amount, Actionable mode) {
        if (amount <= 0 || !target.canExport()) return 0;
        int before = target.item.getMana(target.stack);
        int moved = (int) Math.min(amount, before);
        if (moved == 0 || mode == Actionable.SIMULATE) return moved;
        target.item.addMana(target.stack, -moved);
        return before - target.item.getMana(target.stack);
    }

    @Override
    public long insert(ManaItem target, ManaKey key, long amount, Actionable mode) {
        if (amount <= 0 || !target.item.canReceiveManaFromItem(target.stack, ItemStack.EMPTY)) return 0;
        int before = target.item.getMana(target.stack);
        int moved = (int) Math.clamp((long) target.item.getMaxMana(target.stack) - before, 0L, amount);
        if (moved == 0 || mode == Actionable.SIMULATE) return moved;
        target.item.addMana(target.stack, moved);
        return target.item.getMana(target.stack) - before;
    }

    @Override
    public void playFillSound(EntityPlayer player, ManaKey key) {
        player.playSound(ModSounds.manaPoolCraft, 1, 1);
    }

    @Override
    public void playEmptySound(EntityPlayer player, ManaKey key) {
        player.playSound(ModSounds.manaPoolCraft, 1, 1);
    }

    @Override
    public @Nullable GenericStack getExtractableContent(ManaItem target) {
        return target.canExport() ? getContainedStack(target.stack) : null;
    }

    record ManaItem(ItemStack stack, IManaItem item) {
        boolean canExport() {
            return !item.isNoExport(stack) && item.canExportManaToItem(stack, ItemStack.EMPTY);
        }
    }
}
