package com.circulation.prototype_eng.api.recipe.importing.bloodmagic;

import com.circulation.prototype_eng.api.machine.MachineType;
import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.recipe.RecipeBuilder;
import com.circulation.prototype_eng.api.recipe.importing.ImportedRecipePool;
import com.circulation.prototype_eng.api.recipe.importing.RecipePoolType;
import com.circulation.prototype_eng.integration.recipeimport.bloodmagic.BloodMagicRecipeSources;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public final class AltarRecipePool extends ImportedRecipePool {
    public AltarRecipePool(ResourceLocation id, String title) {
        this(id, title, null);
    }

    public AltarRecipePool(ResourceLocation id, String title, @Nullable OnCreate onCreate) {
        super(id, title, () -> BloodMagicRecipeSources.altar(id, onCreate), RecipePoolType.SINGLE_INPUT);
    }

    private AltarRecipePool(AltarRecipePool original, List<MachineRecipe> recipes, List<MachineType> machines) {
        super(original, recipes, machines);
    }

    @Override
    public AltarRecipePool freeze(List<MachineRecipe> recipes, List<MachineType> machines) {
        return new AltarRecipePool(this, recipes, machines);
    }

    @FunctionalInterface
    public interface OnCreate {
        boolean create(RecipeBuilder recipe, String sourceId, int minimumTier, int lifeEssence, int consumptionPerTick, int drainPerTick);
    }
}
