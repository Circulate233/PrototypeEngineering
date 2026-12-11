package com.circulation.prototype_eng.api.recipe.importing.enderio;

import com.circulation.prototype_eng.api.machine.MachineType;
import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.recipe.importing.ImportedRecipePool;
import com.circulation.prototype_eng.integration.recipeimport.enderio.EnderIoUtilitySources;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public final class WiredChargerRecipePool extends ImportedRecipePool {
    public WiredChargerRecipePool(ResourceLocation id, String title) {
        this(id, title, null);
    }

    public WiredChargerRecipePool(ResourceLocation id, String title, @Nullable EnderIoOnCreate callback) {
        super(id, title, () -> EnderIoUtilitySources.wiredCharger(id, callback));
    }

    private WiredChargerRecipePool(WiredChargerRecipePool original, List<MachineRecipe> recipes, List<MachineType> machines) {
        super(original, recipes, machines);
    }

    @Override
    public WiredChargerRecipePool freeze(List<MachineRecipe> recipes, List<MachineType> machines) {
        return new WiredChargerRecipePool(this, recipes, machines);
    }
}
