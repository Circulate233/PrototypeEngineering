package com.circulation.prototype_eng.api.recipe.importing.enderio;

import com.circulation.prototype_eng.api.machine.MachineType;
import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.recipe.importing.ImportedRecipePool;
import com.circulation.prototype_eng.integration.recipeimport.enderio.EnderIoMachineSources;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public final class SoulBinderRecipePool extends ImportedRecipePool {
    public SoulBinderRecipePool(ResourceLocation id, String title) {
        this(id, title, null);
    }

    public SoulBinderRecipePool(ResourceLocation id, String title, @Nullable SoulBinderOnCreate callback) {
        super(id, title, () -> EnderIoMachineSources.soulBinder(id, callback));
    }

    private SoulBinderRecipePool(SoulBinderRecipePool original, List<MachineRecipe> recipes, List<MachineType> machines) {
        super(original, recipes, machines);
    }

    @Override
    public SoulBinderRecipePool freeze(List<MachineRecipe> recipes, List<MachineType> machines) {
        return new SoulBinderRecipePool(this, recipes, machines);
    }
}
