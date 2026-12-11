package com.circulation.prototype_eng.api.recipe.importing.botania;

import com.circulation.prototype_eng.api.machine.MachineType;
import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.recipe.RecipeBuilder;
import com.circulation.prototype_eng.api.recipe.importing.ImportedRecipePool;
import com.circulation.prototype_eng.api.recipe.importing.RecipePoolType;
import com.circulation.prototype_eng.integration.recipeimport.botania.BotaniaRecipeSources;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public final class BreweryRecipePool extends ImportedRecipePool {
    public BreweryRecipePool(ResourceLocation id, String title) {
        this(id, title, null);
    }

    public BreweryRecipePool(ResourceLocation id, String title, @Nullable OnCreate onCreate) {
        super(id, title, () -> BotaniaRecipeSources.brewery(id, onCreate), RecipePoolType.GENERAL);
    }

    private BreweryRecipePool(BreweryRecipePool original, List<MachineRecipe> recipes, List<MachineType> machines) {
        super(original, recipes, machines);
    }

    @Override
    public BreweryRecipePool freeze(List<MachineRecipe> recipes, List<MachineType> machines) {
        return new BreweryRecipePool(this, recipes, machines);
    }

    @FunctionalInterface
    public interface OnCreate {
        boolean create(RecipeBuilder recipe, String sourceId, String brewId, int baseMana, int mana, ItemStack container);
    }
}
