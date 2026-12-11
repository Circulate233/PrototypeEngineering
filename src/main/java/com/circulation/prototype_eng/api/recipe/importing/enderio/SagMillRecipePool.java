package com.circulation.prototype_eng.api.recipe.importing.enderio;

import com.circulation.prototype_eng.api.machine.MachineType;
import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.recipe.importing.ImportedRecipePool;
import com.circulation.prototype_eng.integration.recipeimport.enderio.EnderIoMachineSources;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public final class SagMillRecipePool extends ImportedRecipePool {
    public SagMillRecipePool(ResourceLocation id, String title) {
        this(id, title, null);
    }

    public SagMillRecipePool(ResourceLocation id, String title, @Nullable EnderIoOnCreate callback) {
        super(id, title, () -> EnderIoMachineSources.sagMill(id, callback));
    }

    private SagMillRecipePool(SagMillRecipePool original, List<MachineRecipe> recipes, List<MachineType> machines) {
        super(original, recipes, machines);
    }

    @Override
    public SagMillRecipePool freeze(List<MachineRecipe> recipes, List<MachineType> machines) {
        return new SagMillRecipePool(this, recipes, machines);
    }
}
