package com.circulation.prototype_eng.machine;

import ae2.api.config.Actionable;
import ae2.api.stacks.AEKeyTypes;
import ae2.api.stacks.GenericStack;
import ae2.api.stacks.KeyCounter;
import com.circulation.prototype_eng.api.machine.ControllerInventory;
import com.circulation.prototype_eng.testsupport.TestResources.Key;
import com.circulation.prototype_eng.testsupport.TestResources.KeyType;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ControllerInventoryTest {
    private static final KeyType TYPE = new KeyType("controller_inventory");
    private static final Key A = new Key(TYPE, "a");
    private static final Key B = new Key(TYPE, "b");

    static {
        AEKeyTypes.register(TYPE);
    }

    private static ControllerInventory inventory(List<Change> changes) {
        var inventory = new ControllerInventory(null,
            (key, amount, slot) -> changes.add(new Change(true, key, amount, slot)),
            (key, amount, slot) -> changes.add(new Change(false, key, amount, slot)));
        inventory.setAvailableSlots(4);
        return inventory;
    }

    @Test
    void actualPartialTransfersReportPositiveLongDeltasAndSimulationHasNoEffects() {
        var changes = new ObjectArrayList<Change>();
        var inventory = inventory(changes);
        long capacity = (long) Integer.MAX_VALUE * 3;
        inventory.setCapacity(TYPE, capacity);
        assertEquals(capacity, inventory.insert(2, A, Long.MAX_VALUE, Actionable.SIMULATE));
        assertNull(inventory.getStack(2));
        assertTrue(changes.isEmpty());
        assertEquals(capacity, inventory.insert(2, A, Long.MAX_VALUE, Actionable.MODULATE));
        assertEquals(0, inventory.insert(2, A, 1, Actionable.MODULATE));
        assertEquals(0, inventory.insert(2, B, 1, Actionable.MODULATE));
        assertEquals(0, inventory.extract(2, B, 1, Actionable.MODULATE));
        assertEquals(capacity, inventory.extract(2, A, Long.MAX_VALUE, Actionable.SIMULATE));
        assertEquals(capacity, inventory.getAmount(2));
        assertEquals(17, inventory.extract(2, A, 17, Actionable.MODULATE));
        assertEquals(capacity - 17, inventory.extract(2, A, Long.MAX_VALUE, Actionable.MODULATE));
        assertEquals(List.of(new Change(true, A, capacity, 2), new Change(false, A, 17, 2),
            new Change(false, A, capacity - 17, 2)), changes);
    }

    @Test
    void replacementAndClearReportBothDirectionsAndClosingRetainsPhysicalContents() {
        var changes = new ObjectArrayList<Change>();
        var inventory = inventory(changes);
        inventory.setStack(3, new GenericStack(A, 100));
        inventory.setStack(3, new GenericStack(A, 100));
        inventory.setStack(3, new GenericStack(B, 40));
        inventory.setAvailableSlots(2);
        assertEquals(0, inventory.insert(3, B, 1, Actionable.MODULATE));
        assertEquals(0, inventory.extract(3, B, 1, Actionable.MODULATE));
        var available = new KeyCounter();
        inventory.getAvailableStacks(available);
        assertTrue(available.isEmpty());
        assertEquals(new GenericStack(B, 40), inventory.getStack(3));
        var slots = new ObjectArrayList<Integer>();
        inventory.forEachAvailable((stack, slot) -> {
            assertNull(stack);
            slots.add(slot);
        });
        assertEquals(List.of(0, 1), slots);
        inventory.clear();
        assertEquals(List.of(new Change(true, A, 100, 3), new Change(false, A, 100, 3),
            new Change(true, B, 40, 3), new Change(false, B, 40, 3)), changes);
    }

    @Test
    void reentrantListenersDoNotChangeTheTransferResult() {
        var reference = new ControllerInventory[1];
        var changes = new ObjectArrayList<Change>();
        reference[0] = new ControllerInventory(null, (key, amount, slot) -> {
            changes.add(new Change(true, key, amount, slot));
            reference[0].extract(slot, key, 4, Actionable.MODULATE);
        }, (key, amount, slot) -> changes.add(new Change(false, key, amount, slot)));
        var inventory = reference[0];
        inventory.setAvailableSlots(1);
        assertEquals(10, inventory.insert(0, A, 10, Actionable.MODULATE));
        assertEquals(6, inventory.getAmount(0));
        assertEquals(List.of(new Change(true, A, 10, 0), new Change(false, A, 4, 0)), changes);
        assertEquals(6, inventory.extract(0, A, 10, Actionable.MODULATE));
        assertNull(inventory.getStack(0));
    }

    @Test
    void sparseLongPersistenceRetainsClosedSlotsWithoutOperationsAndRejectsPartialRestore() {
        var changes = new ObjectArrayList<Change>();
        var original = inventory(changes);
        original.setStack(3, new GenericStack(A, Long.MAX_VALUE));
        original.setAvailableSlots(0);
        var tag = new NBTTagCompound();
        original.writeToNBT(tag, "Inventory");
        var restored = inventory(changes);
        changes.clear();
        restored.readFromNBT(tag, "Inventory");
        assertTrue(changes.isEmpty());
        assertEquals(original.getStack(3), restored.getStack(3));
        var invalid = tag.getTagList("Inventory", 10).copy();
        invalid.appendTag(invalid.getCompoundTagAt(0).copy());
        assertThrows(IllegalArgumentException.class, () -> restored.readFromTag(invalid));
        assertEquals(original.getStack(3), restored.getStack(3));
        var missingKey = new NBTTagList();
        var entry = new NBTTagCompound();
        entry.setInteger("Slot", 0);
        entry.setTag("Key", new NBTTagCompound());
        entry.setLong("Quantity", 5);
        missingKey.appendTag(entry);
        assertThrows(IllegalArgumentException.class, () -> restored.readFromTag(missingKey));
        assertEquals(original.getStack(3), restored.getStack(3));
        assertThrows(IllegalArgumentException.class, () -> restored.setStack(0, new GenericStack(A, 0)));
        assertTrue(changes.isEmpty());
        var wrongElements = new NBTTagList();
        wrongElements.appendTag(new NBTTagString("invalid"));
        tag.setTag("Inventory", wrongElements);
        assertThrows(IllegalArgumentException.class, () -> restored.readFromNBT(tag, "Inventory"));
        assertEquals(original.getStack(3), restored.getStack(3));
    }

    private record Change(boolean insertion, Object key, long amount, int slot) {
    }
}
