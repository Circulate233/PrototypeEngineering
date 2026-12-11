package com.circulation.prototype_eng.api.recipe.importing.ae2;

import com.circulation.prototype_eng.api.machine.MachineType;
import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.recipe.RecipeBuilder;
import com.circulation.prototype_eng.api.recipe.importing.ImportedRecipePool;
import com.circulation.prototype_eng.api.recipe.importing.RecipePoolType;
import com.circulation.prototype_eng.integration.recipeimport.ae2.AeMachineSources;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public final class CrystalFixerRecipePool extends ImportedRecipePool {
    public CrystalFixerRecipePool(ResourceLocation id, String title) {
        this(id, title, null);
    }

    public CrystalFixerRecipePool(ResourceLocation id, String title, @Nullable OnCreate onCreate) {
        super(id, title, () -> AeMachineSources.crystalFixer(id, onCreate), RecipePoolType.GENERAL);
    }

    private CrystalFixerRecipePool(CrystalFixerRecipePool original, List<MachineRecipe> recipes, List<MachineType> machines) {
        super(original, recipes, machines);
    }

    @Override
    public CrystalFixerRecipePool freeze(List<MachineRecipe> recipes, List<MachineType> machines) {
        return new CrystalFixerRecipePool(this, recipes, machines);
    }

    @FunctionalInterface
    public interface OnCreate {
        boolean create(RecipeBuilder recipe, String sourceId, IBlockState inputState, IBlockState outputState, int fuelAmount, double successPercent, long energyFe);
    }
}
