package com.circulation.prototype_eng.structure.tool;

import ae2.api.stacks.AEFluidKey;
import ae2.items.misc.GenericResourcePackageItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import org.jetbrains.annotations.Nullable;

import java.util.function.Consumer;

/**
 * Delivers fluid already extracted from the world, preserving type, amount and NBT.
 */
final class BuilderFluidRecovery {
    private BuilderFluidRecovery() {
    }

    @SuppressWarnings("DataFlowIssue")
    static void deliver(EntityPlayerMP player, IItemHandlerModifiable inventory, FluidStack fluid,
                        @Nullable ConstructionMEAccess ae, @Nullable Consumer<ItemStack> overflow) {
        var key = AEFluidKey.of(fluid);
        int remaining = fluid.amount;
        if (ae != null) remaining -= (int) ae.insert(key, remaining);
        if (remaining == 0) return;
        for (int slot = 0; slot < inventory.getSlots() && remaining > 0; slot++) {
            remaining = fill(player, inventory, slot, fluid, remaining, overflow);
            if (remaining == 0) break;
            var stack = inventory.getStackInSlot(slot);
            var nested = stack.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
            if (nested instanceof IItemHandlerModifiable writable)
                for (int inner = 0; inner < writable.getSlots() && remaining > 0; inner++)
                    remaining = fill(player, writable, inner, fluid, remaining, overflow);
        }
        if (remaining > 0)
            BuilderDropRecovery.give(player, GenericResourcePackageItem.wrap(key, remaining), overflow);
        player.inventory.markDirty();
    }

    private static int fill(EntityPlayer player, IItemHandlerModifiable inventory, int slot, FluidStack fluid, int remaining,
                            @Nullable Consumer<ItemStack> overflow) {
        var original = inventory.getStackInSlot(slot);
        int containers = original.getCount();
        if (containers == 1 && !original.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null)) return remaining;
        for (int attempt = 0; attempt < containers && remaining > 0; attempt++) {
            if (attempt != 0) original = inventory.getStackInSlot(slot);
            var copy = original.copy();
            copy.setCount(1);
            var handler = FluidUtil.getFluidHandler(copy);
            if (handler == null) break;
            fluid.amount = remaining;
            int accepted = handler.fill(fluid, true);
            if (accepted <= 0) break;
            var filled = handler.getContainer();
            if (original.getCount() == 1) {
                inventory.setStackInSlot(slot, filled);
                remaining -= accepted;
                break;
            }
            if (inventory.extractItem(slot, 1, false).isEmpty()) break;
            remaining -= accepted;
            BuilderDropRecovery.give(player, filled, overflow);
        }
        return remaining;
    }
}
