package com.circulation.prototype_eng.api.recipe.importing.astralsorcery;

import com.circulation.prototype_eng.api.machine.MachineType;
import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.recipe.RecipeBuilder;
import com.circulation.prototype_eng.api.recipe.importing.ImportedRecipePool;
import com.circulation.prototype_eng.api.recipe.importing.RecipePoolType;
import com.circulation.prototype_eng.integration.recipeimport.astralsorcery.AstralSources;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public final class GrindstoneRecipePool extends ImportedRecipePool {
    public GrindstoneRecipePool(ResourceLocation id, String title) {
        this(id, title, (OnCreate) null);
    }

    public GrindstoneRecipePool(ResourceLocation id, String title, @Nullable OnCreate onCreate) {
        super(id, title, () -> AstralSources.grindstone(id, onCreate), RecipePoolType.GENERAL);
    }

    public static GrindstoneRecipePool withDetails(ResourceLocation id, String title, OnCreateWithDetails onCreate) {
        return new GrindstoneRecipePool(id, title, onCreate);
    }

    private GrindstoneRecipePool(ResourceLocation id, String title, OnCreateWithDetails onCreate) {
        super(id, title, () -> AstralSources.grindstoneWithDetails(id, onCreate), RecipePoolType.GENERAL);
    }

    private GrindstoneRecipePool(GrindstoneRecipePool original, List<MachineRecipe> recipes, List<MachineType> machines) {
        super(original, recipes, machines);
    }

    @Override
    public GrindstoneRecipePool freeze(List<MachineRecipe> recipes, List<MachineType> machines) {
        return new GrindstoneRecipePool(this, recipes, machines);
    }

    @FunctionalInterface
    public interface OnCreate {
        boolean create(RecipeBuilder recipe, String sourceId);
    }

    @FunctionalInterface
    public interface OnCreateWithDetails {
        boolean create(RecipeBuilder recipe, String sourceId, float doubleChance, ItemStack preview);
    }
}
