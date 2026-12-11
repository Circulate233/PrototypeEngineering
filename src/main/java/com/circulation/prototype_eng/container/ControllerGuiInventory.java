package com.circulation.prototype_eng.container;

import ae2.api.stacks.AEKey;
import ae2.api.stacks.GenericStack;
import ae2.helpers.externalstorage.GenericStackInv;
import ae2.util.ConfigGuiInventory;
import com.circulation.prototype_eng.api.machine.ControllerInventory;
import net.minecraft.item.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

/**
 * Keeps native mutable item edits until Slot.onSlotChanged commits them to AE resource storage.
 */
public final class ControllerGuiInventory extends ConfigGuiInventory {
    private final ItemStack[] items = new ItemStack[ControllerInventory.CAPACITY];
    private final GenericStack[] observed = new GenericStack[ControllerInventory.CAPACITY];

    public ControllerGuiInventory(GenericStackInv inventory) {
        super(inventory);
        if (inventory.size() > ControllerInventory.CAPACITY)
            throw new IllegalArgumentException("Controller inventory exceeds GUI capacity");
    }

    @Override
    public int size() {
        return ControllerInventory.CAPACITY;
    }

    @Override
    public @NotNull ItemStack getStackInSlot(int slot) {
        Objects.checkIndex(slot, size());
        if (slot >= getDelegate().size()) return ItemStack.EMPTY;
        var current = getDelegate().getStack(slot);
        if (items[slot] == null || !Objects.equals(observed[slot], current)) {
            observed[slot] = current;
            items[slot] = super.getStackInSlot(slot);
        }
        return items[slot];
    }

    @Override
    public void setItemDirect(int slot, @NotNull ItemStack stack) {
        Objects.checkIndex(slot, size());
        if (slot >= getDelegate().size()) {
            if (!stack.isEmpty()) throw new IllegalArgumentException("Unavailable controller slot");
            return;
        }
        var replacement = stack.isEmpty() ? null : convertToSuitableStack(stack);
        if (!stack.isEmpty() && replacement == null)
            throw new IllegalArgumentException("Unsupported controller slot resource");
        getDelegate().setStack(slot, replacement);
        items[slot] = null;
    }

    @Override
    @SuppressWarnings("UnstableApiUsage") // Commits vanilla in-place ItemStack mutations.
    public void sendChangeNotification(int slot) {
        Objects.checkIndex(slot, size());
        if (items[slot] == null || slot >= getDelegate().size()) return;
        if (!Objects.equals(observed[slot], getDelegate().getStack(slot))) {
            items[slot] = null;
            return;
        }
        var stack = items[slot];
        var replacement = stack.isEmpty() ? null : convertToSuitableStack(stack);
        if (!stack.isEmpty() && replacement == null)
            throw new IllegalArgumentException("Unsupported controller slot resource");
        getDelegate().setStack(slot, replacement);
        items[slot] = null;
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return slot < getDelegate().size() && super.isItemValid(slot, stack);
    }

    @Override
    public int getSlotLimit(int slot) {
        return slot < getDelegate().size() ? super.getSlotLimit(slot) : 0;
    }

    @Override
    public boolean hasGenericDisplayStack(int slot) {
        return slot < getDelegate().size() && super.hasGenericDisplayStack(slot);
    }

    @Override
    public @Nullable AEKey getDisplayKey(int slot) {
        return slot < getDelegate().size() ? super.getDisplayKey(slot) : null;
    }

    @Override
    public long getDisplayAmount(int slot) {
        return slot < getDelegate().size() ? super.getDisplayAmount(slot) : 0;
    }
}
