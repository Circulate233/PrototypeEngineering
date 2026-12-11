package com.circulation.prototype_eng.api.recipe.importing.astralsorcery;

import com.circulation.prototype_eng.api.machine.MachineType;
import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.recipe.RecipeBuilder;
import com.circulation.prototype_eng.api.recipe.importing.ImportedRecipePool;
import com.circulation.prototype_eng.api.recipe.importing.RecipePoolType;
import com.circulation.prototype_eng.integration.recipeimport.astralsorcery.AstralSources;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public final class LightwellRecipePool extends ImportedRecipePool {
    public LightwellRecipePool(ResourceLocation id, String title) {
        this(id, title, null);
    }

    public LightwellRecipePool(ResourceLocation id, String title, @Nullable OnCreate onCreate) {
        super(id, title, () -> AstralSources.lightwell(id, onCreate), RecipePoolType.GENERAL);
    }

    private LightwellRecipePool(LightwellRecipePool original, List<MachineRecipe> recipes, List<MachineType> machines) {
        super(original, recipes, machines);
    }

    @Override
    public LightwellRecipePool freeze(List<MachineRecipe> recipes, List<MachineType> machines) {
        return new LightwellRecipePool(this, recipes, machines);
    }

    @FunctionalInterface
    public interface OnCreate {
        boolean create(RecipeBuilder recipe, String sourceId, ItemStack catalyst, FluidStack fluid, float productionMultiplier, float shatterMultiplier, int color);
    }

}
