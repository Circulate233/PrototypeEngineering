package com.circulation.prototype_eng.api.recipe.importing.enderio;

import com.circulation.prototype_eng.api.machine.MachineType;
import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.recipe.importing.ImportedRecipePool;
import com.circulation.prototype_eng.integration.recipeimport.enderio.EnderIoMachineSources;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public final class EnchanterRecipePool extends ImportedRecipePool {
    public EnchanterRecipePool(ResourceLocation id, String title) {
        this(id, title, null);
    }

    public EnchanterRecipePool(ResourceLocation id, String title, @Nullable EnchanterOnCreate callback) {
        super(id, title, () -> EnderIoMachineSources.enchanter(id, callback));
    }

    private EnchanterRecipePool(EnchanterRecipePool original, List<MachineRecipe> recipes, List<MachineType> machines) {
        super(original, recipes, machines);
    }

    @Override
    public EnchanterRecipePool freeze(List<MachineRecipe> recipes, List<MachineType> machines) {
        return new EnchanterRecipePool(this, recipes, machines);
    }
}
