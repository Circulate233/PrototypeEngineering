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

public final class InfusionRecipePool extends ImportedRecipePool {
    public InfusionRecipePool(ResourceLocation id, String title) {
        this(id, title, (OnCreate) null);
    }

    public InfusionRecipePool(ResourceLocation id, String title, @Nullable OnCreate onCreate) {
        super(id, title, () -> AstralSources.infusion(id, onCreate), RecipePoolType.GENERAL);
    }

    public static InfusionRecipePool withDetails(ResourceLocation id, String title, OnCreateWithDetails onCreate) {
        return new InfusionRecipePool(id, title, onCreate);
    }

    private InfusionRecipePool(ResourceLocation id, String title, OnCreateWithDetails onCreate) {
        super(id, title, () -> AstralSources.infusionWithDetails(id, onCreate), RecipePoolType.GENERAL);
    }

    private InfusionRecipePool(InfusionRecipePool original, List<MachineRecipe> recipes, List<MachineType> machines) {
        super(original, recipes, machines);
    }

    @Override
    public InfusionRecipePool freeze(List<MachineRecipe> recipes, List<MachineType> machines) {
        return new InfusionRecipePool(this, recipes, machines);
    }

    @FunctionalInterface
    public interface OnCreate {
        boolean create(RecipeBuilder recipe, String sourceId);
    }

    @FunctionalInterface
    public interface OnCreateWithDetails {
        boolean create(RecipeBuilder recipe, String sourceId, int poolCount, float consumptionChance, boolean consumeMultiple, boolean acceptsChalice, ItemStack preview, boolean requiresAdapter);
    }
}
