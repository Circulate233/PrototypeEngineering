package com.circulation.prototype_eng.api.recipe.importing.ae2;

import com.circulation.prototype_eng.api.machine.MachineType;
import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.recipe.RecipeBuilder;
import com.circulation.prototype_eng.api.recipe.importing.ImportedRecipePool;
import com.circulation.prototype_eng.api.recipe.importing.RecipePoolType;
import com.circulation.prototype_eng.integration.recipeimport.ae2.AeWorldSources;
import net.minecraft.block.state.IBlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public final class CraftingUnitUpgradeRecipePool extends ImportedRecipePool {
    public CraftingUnitUpgradeRecipePool(ResourceLocation id, String title) {
        this(id, title, null);
    }

    public CraftingUnitUpgradeRecipePool(ResourceLocation id, String title, @Nullable OnCreate onCreate) {
        super(id, title, () -> AeWorldSources.craftingUnitUpgrade(id, onCreate), RecipePoolType.GENERAL);
    }

    private CraftingUnitUpgradeRecipePool(CraftingUnitUpgradeRecipePool original, List<MachineRecipe> recipes, List<MachineType> machines) {
        super(original, recipes, machines);
    }

    @Override
    public CraftingUnitUpgradeRecipePool freeze(List<MachineRecipe> recipes, List<MachineType> machines) {
        return new CraftingUnitUpgradeRecipePool(this, recipes, machines);
    }

    @FunctionalInterface
    public interface OnCreate {
        boolean create(RecipeBuilder recipe, String sourceId, IBlockState inputState, IBlockState outputState, ItemStack upgrade);
    }
}
