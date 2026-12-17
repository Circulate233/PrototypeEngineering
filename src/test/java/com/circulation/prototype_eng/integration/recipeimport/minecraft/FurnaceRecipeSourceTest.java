package com.circulation.prototype_eng.integration.recipeimport.minecraft;

import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.*;
import java.util.*;
import java.util.stream.Collectors;
import static org.junit.jupiter.api.Assertions.*;

class FurnaceRecipeSourceTest {
    @BeforeAll static void bootstrap() { Bootstrap.register(); }

    private static Set<ResourceLocation> ids(List<MachineRecipe> recipes) {
        return recipes.stream().map(MachineRecipe::id).collect(Collectors.toSet());
    }

    @Test void addingAndRemovingOtherRecipesDoesNotRenameTheRemainingSource() {
        var sources = FurnaceRecipes.instance().getSmeltingList();
        var original = new HashMap<>(sources);
        var first = new ItemStack(Items.IRON_INGOT);
        var second = new ItemStack(Items.GOLD_INGOT);
        var extra = new ItemStack(Items.APPLE);
        var pool = new ResourceLocation("furnace_identity:pool");
        try {
            sources.clear();
            sources.put(first, new ItemStack(Items.DIAMOND));
            sources.put(second, new ItemStack(Items.EMERALD));
            var before = ids(FurnaceRecipeSource.read(pool));
            assertEquals(2, before.size());
            sources.put(extra, new ItemStack(Items.COAL));
            assertTrue(ids(FurnaceRecipeSource.read(pool)).containsAll(before));
            sources.remove(first);
            sources.remove(extra);
            var after = ids(FurnaceRecipeSource.read(pool));
            assertEquals(1, after.size());
            assertTrue(before.containsAll(after));
        } finally {
            sources.clear();
            sources.putAll(original);
        }
    }
}
