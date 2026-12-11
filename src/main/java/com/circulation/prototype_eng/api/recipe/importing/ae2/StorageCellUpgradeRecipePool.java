package com.circulation.prototype_eng.api.recipe.importing.ae2;

import com.circulation.prototype_eng.api.machine.MachineType;
import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.recipe.RecipeBuilder;
import com.circulation.prototype_eng.api.recipe.importing.ImportedRecipePool;
import com.circulation.prototype_eng.api.recipe.importing.RecipePoolType;
import com.circulation.prototype_eng.integration.recipeimport.ae2.AeCraftingSources;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public final class StorageCellUpgradeRecipePool extends ImportedRecipePool {
    public StorageCellUpgradeRecipePool(ResourceLocation id, String title) {
        this(id, title, null);
    }

    public StorageCellUpgradeRecipePool(ResourceLocation id, String title, @Nullable OnCreate onCreate) {
        super(id, title, () -> AeCraftingSources.storageCellUpgrade(id, onCreate), RecipePoolType.GENERAL);
    }

    private StorageCellUpgradeRecipePool(StorageCellUpgradeRecipePool original, List<MachineRecipe> recipes, List<MachineType> machines) {
        super(original, recipes, machines);
    }

    @Override
    public StorageCellUpgradeRecipePool freeze(List<MachineRecipe> recipes, List<MachineType> machines) {
        return new StorageCellUpgradeRecipePool(this, recipes, machines);
    }

    @FunctionalInterface
    public interface OnCreate {
        boolean create(RecipeBuilder recipe, String sourceId, ItemStack inputCell, ItemStack inputComponent, ItemStack outputCell, ItemStack returnedComponent);
    }
}
