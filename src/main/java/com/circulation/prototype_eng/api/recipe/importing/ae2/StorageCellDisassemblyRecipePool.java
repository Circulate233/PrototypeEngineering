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

public final class StorageCellDisassemblyRecipePool extends ImportedRecipePool {
    public StorageCellDisassemblyRecipePool(ResourceLocation id, String title) {
        this(id, title, null);
    }

    public StorageCellDisassemblyRecipePool(ResourceLocation id, String title, @Nullable OnCreate onCreate) {
        super(id, title, () -> AeCraftingSources.storageCellDisassembly(id, onCreate), RecipePoolType.SINGLE_INPUT);
    }

    private StorageCellDisassemblyRecipePool(StorageCellDisassemblyRecipePool original, List<MachineRecipe> recipes, List<MachineType> machines) {
        super(original, recipes, machines);
    }

    @Override
    public StorageCellDisassemblyRecipePool freeze(List<MachineRecipe> recipes, List<MachineType> machines) {
        return new StorageCellDisassemblyRecipePool(this, recipes, machines);
    }

    @FunctionalInterface
    public interface OnCreate {
        boolean create(RecipeBuilder recipe, String sourceId, ItemStack cell, ItemStack[] components, boolean portable);
    }
}
