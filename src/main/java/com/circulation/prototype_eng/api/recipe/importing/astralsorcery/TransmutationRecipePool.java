package com.circulation.prototype_eng.api.recipe.importing.astralsorcery;

import com.circulation.prototype_eng.api.machine.MachineType;
import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.recipe.RecipeBuilder;
import com.circulation.prototype_eng.api.recipe.importing.ImportedRecipePool;
import com.circulation.prototype_eng.api.recipe.importing.RecipePoolType;
import com.circulation.prototype_eng.integration.recipeimport.astralsorcery.AstralSources;
import net.minecraft.block.state.IBlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public final class TransmutationRecipePool extends ImportedRecipePool {
    public TransmutationRecipePool(ResourceLocation id, String title) {
        this(id, title, (OnCreate) null);
    }

    public TransmutationRecipePool(ResourceLocation id, String title, @Nullable OnCreate onCreate) {
        super(id, title, () -> AstralSources.transmutation(id, onCreate), RecipePoolType.GENERAL);
    }

    public static TransmutationRecipePool withDetails(ResourceLocation id, String title, OnCreateWithDetails onCreate) {
        return new TransmutationRecipePool(id, title, onCreate);
    }

    private TransmutationRecipePool(ResourceLocation id, String title, OnCreateWithDetails onCreate) {
        super(id, title, () -> AstralSources.transmutationWithDetails(id, onCreate), RecipePoolType.GENERAL);
    }

    private TransmutationRecipePool(TransmutationRecipePool original, List<MachineRecipe> recipes, List<MachineType> machines) {
        super(original, recipes, machines);
    }

    @Override
    public TransmutationRecipePool freeze(List<MachineRecipe> recipes, List<MachineType> machines) {
        return new TransmutationRecipePool(this, recipes, machines);
    }

    @FunctionalInterface
    public interface OnCreate {
        boolean create(RecipeBuilder recipe, String sourceId);
    }

    @FunctionalInterface
    public interface OnCreateWithDetails {
        boolean create(RecipeBuilder recipe, String sourceId, double beamCost, int starlight, @Nullable String focus, ItemStack input, IBlockState outputState);
    }
}
