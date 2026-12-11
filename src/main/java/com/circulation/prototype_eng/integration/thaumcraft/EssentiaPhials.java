package com.circulation.prototype_eng.integration.thaumcraft;

import ae2.api.behaviors.ContainerItemStrategy;
import ae2.api.config.Actionable;
import ae2.api.stacks.GenericStack;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.ItemHandlerHelper;
import org.jetbrains.annotations.Nullable;
import thaumcraft.api.aspects.Aspect;
import thaumcraft.api.aspects.IEssentiaContainerItem;
import thaumcraft.api.items.ItemsTC;
import thaumcraft.common.items.consumables.ItemPhial;
import thaumcraft.common.lib.SoundsTC;

@SuppressWarnings("UnstableApiUsage")
final class EssentiaPhials implements ContainerItemStrategy<EssentiaKey, EssentiaPhials.Context> {
    static final int AMOUNT = 10;

    static @Nullable Aspect filledAspect(ItemStack stack) {
        if (stack.isEmpty() || stack.getItem() != ItemsTC.phial || stack.getMetadata() != 1) return null;
        var aspects = ((IEssentiaContainerItem) stack.getItem()).getAspects(stack);
        var aspect = EssentiaHatchBlock.singleAspect(aspects);
        return aspect != null && aspects.getAmount(aspect) == AMOUNT ? aspect : null;
    }

    private static @Nullable Context find(EntityPlayer player, int slot, ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() == ItemsTC.phial ? new Context(player, slot) : null;
    }

    @Override
    public @Nullable GenericStack getContainedStack(ItemStack stack) {
        var aspect = filledAspect(stack);
        return aspect == null ? null : new GenericStack(ThaumcraftIntegration.key(aspect), AMOUNT);
    }

    @Override
    public @Nullable Context findCarriedContext(EntityPlayer player, Container container) {
        return find(player, -1, player.inventory.getItemStack());
    }

    @Override
    public @Nullable Context findPlayerSlotContext(EntityPlayer player, int slot) {
        return find(player, slot, player.inventory.getStackInSlot(slot));
    }

    @Override
    public long extract(Context context, EssentiaKey key, long amount, Actionable mode) {
        var stack = context.stack();
        if (filledAspect(stack) != key.aspect() || !context.accepts(amount, mode)) return 0;
        if (mode == Actionable.MODULATE) context.replaceOne(stack, new ItemStack(ItemsTC.phial));
        return AMOUNT;
    }

    @Override
    public long insert(Context context, EssentiaKey key, long amount, Actionable mode) {
        var stack = context.stack();
        if (stack.isEmpty() || stack.getItem() != ItemsTC.phial || stack.getMetadata() != 0 || !context.accepts(amount, mode))
            return 0;
        if (mode == Actionable.MODULATE) context.replaceOne(stack, ItemPhial.makeFilledPhial(key.aspect()));
        return AMOUNT;
    }

    @Override
    public void playFillSound(EntityPlayer player, EssentiaKey key) {
        player.playSound(SoundsTC.jar, 1, 1);
    }

    @Override
    public void playEmptySound(EntityPlayer player, EssentiaKey key) {
        player.playSound(SoundsTC.jar, 1, 1);
    }

    @Override
    public @Nullable GenericStack getExtractableContent(Context context) {
        return getContainedStack(context.stack());
    }

    record Context(EntityPlayer player, int slot) {
        ItemStack stack() {
            return slot == -1 ? player.inventory.getItemStack() : player.inventory.getStackInSlot(slot);
        }

        boolean accepts(long amount, Actionable mode) {
            return amount >= AMOUNT || amount > 0 && slot == -1 && mode == Actionable.SIMULATE;
        }

        void replaceOne(ItemStack original, ItemStack result) {
            if (original.getCount() == 1) {
                if (slot == -1) player.inventory.setItemStack(result);
                else player.inventory.setInventorySlotContents(slot, result);
            } else {
                original.shrink(1);
                ItemHandlerHelper.giveItemToPlayer(player, result);
            }
        }
    }
}
