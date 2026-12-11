package com.circulation.prototype_eng.api.recipe.importing.bloodmagic;

import com.circulation.prototype_eng.api.machine.MachineType;
import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.recipe.RecipeBuilder;
import com.circulation.prototype_eng.api.recipe.importing.ImportedRecipePool;
import com.circulation.prototype_eng.api.recipe.importing.RecipePoolType;
import com.circulation.prototype_eng.integration.recipeimport.bloodmagic.BloodMagicRecipeSources;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public final class LivingArmourDowngradeRecipePool extends ImportedRecipePool {
    public LivingArmourDowngradeRecipePool(ResourceLocation id, String title) {
        this(id, title, null);
    }

    public LivingArmourDowngradeRecipePool(ResourceLocation id, String title, @Nullable OnCreate onCreate) {
        super(id, title, () -> BloodMagicRecipeSources.livingArmourDowngrade(id, onCreate), RecipePoolType.GENERAL);
    }

    private LivingArmourDowngradeRecipePool(LivingArmourDowngradeRecipePool original, List<MachineRecipe> recipes, List<MachineType> machines) {
        super(original, recipes, machines);
    }

    @Override
    public LivingArmourDowngradeRecipePool freeze(List<MachineRecipe> recipes, List<MachineType> machines) {
        return new LivingArmourDowngradeRecipePool(this, recipes, machines);
    }

    @FunctionalInterface
    public interface OnCreate {
        boolean create(RecipeBuilder recipe, String sourceId, String upgradeId, int level, int upgradeCost, ItemStack key);
    }
}
