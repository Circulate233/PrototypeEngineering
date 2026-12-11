package com.circulation.prototype_eng.api.recipe.importing.ae2;

import com.circulation.prototype_eng.api.machine.MachineType;
import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.recipe.RecipeBuilder;
import com.circulation.prototype_eng.api.recipe.importing.ImportedRecipePool;
import com.circulation.prototype_eng.api.recipe.importing.RecipePoolType;
import com.circulation.prototype_eng.integration.recipeimport.ae2.AeMachineSources;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public final class CrystalAssemblerRecipePool extends ImportedRecipePool {
    public CrystalAssemblerRecipePool(ResourceLocation id, String title) {
        this(id, title, null);
    }

    public CrystalAssemblerRecipePool(ResourceLocation id, String title, @Nullable OnCreate onCreate) {
        super(id, title, () -> AeMachineSources.crystalAssembler(id, onCreate), RecipePoolType.GENERAL);
    }

    private CrystalAssemblerRecipePool(CrystalAssemblerRecipePool original, List<MachineRecipe> recipes, List<MachineType> machines) {
        super(original, recipes, machines);
    }

    @Override
    public CrystalAssemblerRecipePool freeze(List<MachineRecipe> recipes, List<MachineType> machines) {
        return new CrystalAssemblerRecipePool(this, recipes, machines);
    }

    @FunctionalInterface
    public interface OnCreate {
        boolean create(RecipeBuilder recipe, String sourceId, String fluidId, long fluidAmount, int[] itemAmounts, long energyFePerTick);
    }
}
