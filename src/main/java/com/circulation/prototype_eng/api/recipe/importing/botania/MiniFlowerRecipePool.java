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

public final class MiniFlowerRecipePool extends ImportedRecipePool {
    public MiniFlowerRecipePool(ResourceLocation id, String title) {
        this(id, title, null);
    }

    public MiniFlowerRecipePool(ResourceLocation id, String title, @Nullable OnCreate onCreate) {
        super(id, title, () -> BotaniaRecipeSources.miniFlower(id, onCreate), RecipePoolType.GENERAL);
    }

    private MiniFlowerRecipePool(MiniFlowerRecipePool original, List<MachineRecipe> recipes, List<MachineType> machines) {
        super(original, recipes, machines);
    }

    @Override
    public MiniFlowerRecipePool freeze(List<MachineRecipe> recipes, List<MachineType> machines) {
        return new MiniFlowerRecipePool(this, recipes, machines);
    }

    @FunctionalInterface
    public interface OnCreate {
        boolean create(RecipeBuilder recipe, String sourceId, int mana, @Nullable IBlockState catalyst, String flowerId, String miniFlowerId);
    }
}
