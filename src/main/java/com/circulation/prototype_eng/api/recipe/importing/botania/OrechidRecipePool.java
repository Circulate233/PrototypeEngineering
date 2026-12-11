package com.circulation.prototype_eng.api.recipe.importing.botania;

import com.circulation.prototype_eng.api.machine.MachineType;
import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.recipe.RecipeBuilder;
import com.circulation.prototype_eng.api.recipe.importing.ImportedRecipePool;
import com.circulation.prototype_eng.api.recipe.importing.RecipePoolType;
import com.circulation.prototype_eng.integration.recipeimport.botania.BotaniaFlowerSources;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public final class OrechidRecipePool extends ImportedRecipePool {
    public OrechidRecipePool(ResourceLocation id, String title) {
        this(id, title, null);
    }

    public OrechidRecipePool(ResourceLocation id, String title, @Nullable OnCreate onCreate) {
        super(id, title, () -> BotaniaFlowerSources.orechid(id, onCreate), RecipePoolType.GENERAL);
    }

    private OrechidRecipePool(OrechidRecipePool original, List<MachineRecipe> recipes, List<MachineType> machines) {
        super(original, recipes, machines);
    }

    @Override
    public OrechidRecipePool freeze(List<MachineRecipe> recipes, List<MachineType> machines) {
        return new OrechidRecipePool(this, recipes, machines);
    }

    @FunctionalInterface
    public interface OnCreate {
        boolean create(RecipeBuilder recipe, String sourceId, int mana, int durationTicks, NBTTagCompound oreWeights);
    }
}
