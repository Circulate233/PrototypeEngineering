package com.circulation.prototype_eng.api.recipe.importing.enderio;

import com.circulation.prototype_eng.api.machine.MachineType;
import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.recipe.importing.ImportedRecipePool;
import com.circulation.prototype_eng.integration.recipeimport.enderio.EnderIoGeneratorSources;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public final class FrankenZombieGeneratorRecipePool extends ImportedRecipePool {
    public FrankenZombieGeneratorRecipePool(ResourceLocation id, String title) {
        this(id, title, null);
    }

    public FrankenZombieGeneratorRecipePool(ResourceLocation id, String title, @Nullable EnderIoOnCreate callback) {
        super(id, title, () -> EnderIoGeneratorSources.frankenZombieGenerator(id, callback));
    }

    private FrankenZombieGeneratorRecipePool(FrankenZombieGeneratorRecipePool original, List<MachineRecipe> recipes, List<MachineType> machines) {
        super(original, recipes, machines);
    }

    @Override
    public FrankenZombieGeneratorRecipePool freeze(List<MachineRecipe> recipes, List<MachineType> machines) {
        return new FrankenZombieGeneratorRecipePool(this, recipes, machines);
    }
}
