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

public final class AlchemyTableRecipePool extends ImportedRecipePool {
    public AlchemyTableRecipePool(ResourceLocation id, String title) {
        this(id, title, null);
    }

    public AlchemyTableRecipePool(ResourceLocation id, String title, @Nullable OnCreate onCreate) {
        super(id, title, () -> BloodMagicRecipeSources.alchemyTable(id, onCreate), RecipePoolType.GENERAL);
    }

    private AlchemyTableRecipePool(AlchemyTableRecipePool original, List<MachineRecipe> recipes, List<MachineType> machines) {
        super(original, recipes, machines);
    }

    @Override
    public AlchemyTableRecipePool freeze(List<MachineRecipe> recipes, List<MachineType> machines) {
        return new AlchemyTableRecipePool(this, recipes, machines);
    }

    @FunctionalInterface
    public interface OnCreate {
        boolean create(RecipeBuilder recipe, String sourceId, int minimumOrbTier, int lifeEssence, int durationTicks, String nativeRecipeClass, boolean requiresAdapter);
    }
}
