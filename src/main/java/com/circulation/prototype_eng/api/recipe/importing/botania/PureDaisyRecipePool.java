package com.circulation.prototype_eng.api.recipe.importing.botania;

import com.circulation.prototype_eng.api.machine.MachineType;
import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.recipe.RecipeBuilder;
import com.circulation.prototype_eng.api.recipe.importing.ImportedRecipePool;
import com.circulation.prototype_eng.api.recipe.importing.RecipePoolType;
import com.circulation.prototype_eng.integration.recipeimport.botania.BotaniaRecipeSources;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public final class PureDaisyRecipePool extends ImportedRecipePool {
    public PureDaisyRecipePool(ResourceLocation id, String title) {
        this(id, title, null);
    }

    public PureDaisyRecipePool(ResourceLocation id, String title, @Nullable OnCreate onCreate) {
        super(id, title, () -> BotaniaRecipeSources.daisy(id, onCreate), RecipePoolType.SINGLE_INPUT);
    }

    private PureDaisyRecipePool(PureDaisyRecipePool original, List<MachineRecipe> recipes, List<MachineType> machines) {
        super(original, recipes, machines);
    }

    @Override
    public PureDaisyRecipePool freeze(List<MachineRecipe> recipes, List<MachineType> machines) {
        return new PureDaisyRecipePool(this, recipes, machines);
    }

    @FunctionalInterface
    public interface OnCreate {
        boolean create(RecipeBuilder recipe, String sourceId, int durationTicks, String inputOre, @Nullable IBlockState inputState, IBlockState outputState, boolean requiresAdapter);
    }
}
