package com.circulation.prototype_eng.integration.recipeimport;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.*;
import net.minecraftforge.fluids.*;
import org.junit.jupiter.api.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class RecipeSourceOrderTest {
    @BeforeAll static void bootstrap() { Bootstrap.register(); }

    private static ItemStack stack(int value, boolean reverse) {
        var item = new ItemStack(Items.DIAMOND);
        var tag = new NBTTagCompound();
        if (reverse) { tag.setInteger("z", 9); tag.setInteger("a", value); }
        else { tag.setInteger("a", value); tag.setInteger("z", 9); }
        item.setTagCompound(tag);
        return item;
    }

    @Test void itemOrderingUsesNumericMetadataAndTagsAndKeepsEqualSourcesStable() {
        var order = new RecipeSourceOrder();
        var first = stack(2, true);
        var equal = stack(2, false);
        var later = stack(10, false);
        var before = first.copy();
        var sorted = new ArrayList<>(List.of(later, first, equal));
        sorted.sort(order::compareStacks);
        assertEquals(List.of(first, equal, later), sorted);
        assertEquals(0, order.compareStacks(first, equal));
        assertTrue(ItemStack.areItemStacksEqual(before, first));
        var big = new ItemStack(Items.DIAMOND, 1, 10);
        var small = new ItemStack(Items.DIAMOND, 1, 2);
        assertTrue(order.compareStacks(small, big) < 0);
    }

    @Test void nestedTypedTagsAndFluidTagsAreComparedWithoutTextRendering() {
        var order = new RecipeSourceOrder();
        var a = new NBTTagCompound() { @Override public String toString() { throw new AssertionError("No text rendering"); } };
        var b = new NBTTagCompound() { @Override public String toString() { throw new AssertionError("No text rendering"); } };
        var x = new NBTTagList(); x.appendTag(new NBTTagLong(Long.MAX_VALUE - 1));
        var y = new NBTTagList(); y.appendTag(new NBTTagLong(Long.MAX_VALUE));
        a.setTag("nested", x); b.setTag("nested", y);
        assertTrue(order.key(a).compareTo(order.key(b)) < 0);
        assertTrue(order.key(new NBTTagLongArray(new long[]{2, 3})).compareTo(order.key(new NBTTagLongArray(new long[]{2, 10}))) < 0);
        var fluid = FluidRegistry.WATER;
        var left = new FluidStack(fluid, 10, a);
        var right = new FluidStack(fluid, 10, b);
        assertTrue(order.key(left).compareTo(order.key(right)) < 0);
        assertTrue(order.key(new NBTTagInt(1)).compareTo(order.key(new NBTTagLong(1))) < 0);
    }

    @Test void sourceCollectionsAreSortedWithoutMutatingInputs() {
        var order = new RecipeSourceOrder();
        var source = List.of(stack(10, false), stack(2, true));
        var sorted = order.stacks(source);
        assertSame(source.get(1), sorted.getFirst());
        assertSame(source.getFirst(), source.get(0));
        assertEquals(0, order.key(sorted, 7, true).compareTo(order.key(order.stacks(List.of(source.get(1), source.get(0))), 7, true)));
    }
    @Test void contentIdentitiesIgnoreEnumerationAndTagInsertionOrder() {
        var order = new RecipeSourceOrder();
        var original = stack(2, true);
        var equivalent = stack(2, false);
        var different = stack(3, true);
        var originalId = order.key(original, List.of(1, 2), 10).fingerprint();
        assertEquals(originalId, new RecipeSourceOrder().key(equivalent, List.of(1, 2), 10).fingerprint());
        assertNotEquals(originalId, order.key(different, List.of(1, 2), 10).fingerprint());
        assertNotEquals(originalId, order.key(equivalent, List.of(2, 1), 10).fingerprint());
        assertEquals(RegisteredRecipeImports.stackKey(original), RegisteredRecipeImports.stackKey(equivalent));
        var first = new HashMap<ItemStack, String>();
        for (var item : List.of(original, different)) first.put(item, order.key(item).fingerprint());
        for (var item : List.of(stack(0, true), different, original)) {
            var id = order.key(item).fingerprint();
            if (first.containsKey(item)) assertEquals(first.get(item), id);
        }
    }

}
