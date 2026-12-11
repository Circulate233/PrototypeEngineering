package com.circulation.prototype_eng.api.machine;

import ae2.api.config.Actionable;
import ae2.api.stacks.AEItemKey;
import ae2.api.stacks.AEKey;
import ae2.api.stacks.GenericStack;
import ae2.api.stacks.KeyCounter;
import ae2.helpers.externalstorage.GenericStackInv;
import com.circulation.prototype_eng.api.persistence.ResourceKeyNbt;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.Objects;
import java.util.Set;
import java.util.function.ObjIntConsumer;

/**
 * Controller-owned AE resources. Access requires joined, exclusive owner-thread execution.
 */
public final class ControllerInventory extends GenericStackInv {
    public static final int CAPACITY = 16;
    private static final GenericStackInv EMPTY = new GenericStackInv(Set.of(), null, Mode.STORAGE, 0);
    private final OperationListener inserted;
    private final OperationListener extracted;
    private int availableSlots;

    public ControllerInventory(@Nullable Runnable changed) {
        this(changed, (_, _, _) -> {
        }, (_, _, _) -> {
        });
    }

    public ControllerInventory(@Nullable Runnable changed, OperationListener inserted, OperationListener extracted) {
        super(changed, CAPACITY);
        this.inserted = Objects.requireNonNull(inserted);
        this.extracted = Objects.requireNonNull(extracted);
    }

    public static GenericStackInv empty() {
        return EMPTY;
    }

    public static int requireSlotCount(int count) {
        if (count < 0 || count > CAPACITY)
            throw new IllegalArgumentException("Controller inventory slots must be between 0 and " + CAPACITY);
        return count;
    }

    public int availableSlots() {
        return availableSlots;
    }

    /**
     * Closing a slot retains its contents through save/load and controller drops.
     */
    public void setAvailableSlots(int count) {
        availableSlots = requireSlotCount(count);
    }

    public boolean isAvailable(int slot) {
        return slot >= 0 && slot < availableSlots;
    }

    @Override
    public boolean isAllowedIn(int slot, AEKey key) {
        Objects.checkIndex(slot, size());
        return isAvailable(slot) && super.isAllowedIn(slot, key);
    }

    /**
     * Trusted direct replacement also reports actual resource deltas; loading uses readFromNBT.
     */
    @Override
    public void setStack(int slot, @Nullable GenericStack stack) {
        Objects.checkIndex(slot, size());
        if (stack != null) validate(stack);
        var previous = stacks[slot];
        if (Objects.equals(previous, stack)) return;
        stacks[slot] = stack;
        onChange();
        boolean sameKey = previous != null && stack != null && previous.what().equals(stack.what());
        long removed = previous == null ? 0 : previous.amount() - (sameKey ? stack.amount() : 0);
        long added = stack == null ? 0 : stack.amount() - (sameKey ? previous.amount() : 0);
        if (removed > 0) extracted.accept(previous.what(), removed, slot);
        if (added > 0) inserted.accept(stack.what(), added, slot);
    }

    private void validate(GenericStack stack) {
        if (!isSupportedType(stack.what()) || stack.amount() <= 0 || stack.amount() > getMaxAmount(stack.what()))
            throw new IllegalArgumentException("Invalid controller resource or quantity: " + stack);
    }

    @Override
    public long insert(int slot, AEKey key, long amount, Actionable mode) {
        Objects.requireNonNull(key);
        Objects.requireNonNull(mode);
        Objects.checkIndex(slot, size());
        if (amount < 0) throw new IllegalArgumentException("Negative insertion amount");
        if (!canInsert() || !isAllowedIn(slot, key)) return 0;
        var current = getStack(slot);
        if (current != null && !current.what().equals(key)) return 0;
        long stored = current == null ? 0 : current.amount();
        long accepted = Math.clamp(getMaxAmount(key) - stored, 0, amount);
        if (accepted > 0 && mode == Actionable.MODULATE) setStack(slot, new GenericStack(key, stored + accepted));
        return accepted;
    }

    @Override
    public long extract(int slot, AEKey key, long amount, Actionable mode) {
        Objects.requireNonNull(key);
        Objects.requireNonNull(mode);
        Objects.checkIndex(slot, size());
        if (amount < 0) throw new IllegalArgumentException("Negative extraction amount");
        var current = getStack(slot);
        if (!canExtract() || !isAvailable(slot) || current == null || !current.what().equals(key)) return 0;
        long taken = Math.min(amount, current.amount());
        if (taken > 0 && mode == Actionable.MODULATE)
            setStack(slot, taken == current.amount() ? null : new GenericStack(key, current.amount() - taken));
        return taken;
    }

    @Override
    public void getAvailableStacks(KeyCounter out) {
        forEachAvailable((stack, _) -> {
            if (stack != null) out.add(stack.what(), stack.amount());
        });
    }

    public void forEachAvailable(ObjIntConsumer<? super GenericStack> visitor) {
        for (int slot = 0; slot < availableSlots; slot++) visitor.accept(stacks[slot], slot);
    }

    public void forEachStored(ObjIntConsumer<? super GenericStack> visitor) {
        for (int slot = 0; slot < size(); slot++)
            if (stacks[slot] != null) visitor.accept(stacks[slot], slot);
    }

    @Override
    public NBTTagList writeToTag() {
        var saved = new NBTTagList();
        forEachStored((stack, slot) -> {
            var entry = new NBTTagCompound();
            entry.setInteger("Slot", slot);
            entry.setTag("Key", ResourceKeyNbt.INSTANCE.encode(stack.what()));
            entry.setLong("Quantity", stack.amount());
            saved.appendTag(entry);
        });
        return saved;
    }

    public void writeToNBT(NBTTagCompound tag, String key) {
        writeToChildTag(tag, key);
    }

    /**
     * Parses all entries before replacement. Old item-only saves are explicitly migrated.
     */
    @Override
    public void readFromTag(NBTTagList saved) {
        if (!saved.isEmpty() && saved.getTagType() != 10)
            throw new IllegalArgumentException("Controller inventory entries must be compounds");
        if (saved.tagCount() > size()) throw new IllegalArgumentException("Too many controller inventory entries");
        var replacement = new GenericStack[size()];
        for (int index = 0; index < saved.tagCount(); index++) {
            var entry = saved.getCompoundTagAt(index);
            if (!entry.hasKey("Slot", 3)) throw new IllegalArgumentException("Missing controller slot index");
            int slot = Objects.checkIndex(entry.getInteger("Slot"), size());
            GenericStack stack;
            if (entry.hasKey("Key", 10)) {
                if (!entry.hasKey("Quantity", 4))
                    throw new IllegalArgumentException("Missing controller resource quantity");
                stack = new GenericStack(ResourceKeyNbt.INSTANCE.decode(entry.getCompoundTag("Key")), entry.getLong("Quantity"));
            } else {
                if (!entry.hasKey("id", 8)) throw new IllegalArgumentException("Missing controller resource key");
                var item = new ItemStack(entry);
                var itemKey = AEItemKey.of(item);
                if (itemKey == null) throw new IllegalArgumentException("Invalid saved controller item");
                stack = new GenericStack(itemKey, item.getCount());
            }
            validate(stack);
            if (replacement[slot] != null) throw new IllegalArgumentException("Duplicate controller inventory slot");
            replacement[slot] = stack;
        }
        System.arraycopy(replacement, 0, stacks, 0, size());
    }

    @Override
    public void readFromChildTag(NBTTagCompound tag, String name) {
        if (!tag.hasKey(name)) {
            Arrays.fill(stacks, null);
            return;
        }
        if (!tag.hasKey(name, 9)) throw new IllegalArgumentException("Controller inventory requires a list");
        readFromTag((NBTTagList) tag.getTag(name));
    }

    public void readFromNBT(NBTTagCompound tag, String key) {
        readFromChildTag(tag, key);
    }

    @Override
    public void clear() {
        for (int slot = 0; slot < size(); slot++) setStack(slot, null);
    }

    @FunctionalInterface
    public interface OperationListener {
        void accept(AEKey key, long amount, int slot);
    }
}
