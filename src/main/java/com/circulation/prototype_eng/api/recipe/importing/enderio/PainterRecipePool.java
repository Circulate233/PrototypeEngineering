package com.circulation.prototype_eng.api.recipe.importing.enderio;

import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.machine.MachineType;
import com.circulation.prototype_eng.api.recipe.importing.ImportedRecipePool;
import com.circulation.prototype_eng.integration.recipeimport.enderio.EnderIoUtilitySources;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Supplier;

public final class PainterRecipePool extends ImportedRecipePool {
    public PainterRecipePool(ResourceLocation id, String title, ItemStack paint) {
        this(id, title, paint, null);
    }

    public PainterRecipePool(ResourceLocation id, String title, ItemStack paint, @Nullable EnderIoOnCreate callback) {
        super(id, title, source(id, paint.copy(), callback));
    }

    private static Supplier<List<MachineRecipe>> source(ResourceLocation id, ItemStack paint, @Nullable EnderIoOnCreate callback) {
        paint.setCount(1);
        return () -> EnderIoUtilitySources.painter(id, paint, callback);
    }

    private PainterRecipePool(PainterRecipePool original, List<MachineRecipe> recipes, List<MachineType> machines) {
        super(original, recipes, machines);
    }

    @Override
    public PainterRecipePool freeze(List<MachineRecipe> recipes, List<MachineType> machines) {
        return new PainterRecipePool(this, recipes, machines);
    }
}
