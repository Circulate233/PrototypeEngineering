package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.ae2;

import com.circulation.prototype_eng.api.recipe.importing.ae2.EntropyRecipePool;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeBuilder;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipePool;
import crafttweaker.annotations.ZenRegister;
import crafttweaker.api.minecraft.CraftTweakerMC;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

@SuppressWarnings("unused")
@ZenRegister
@ZenClass("mods.prototype_eng.recipe.importing.ae2.EntropyRecipePool")
public final class ZenEntropyRecipePool extends ZenRecipePool {
    private ZenEntropyRecipePool(EntropyRecipePool pool, String revision) {
        super(pool, revision);
    }

    @ZenMethod
    public static ZenEntropyRecipePool create(String id, String title, String revision) {
        return create(id, title, revision, null);
    }

    @ZenMethod
    public static ZenEntropyRecipePool create(String id, String title, String revision, @Nullable ZenEntropyImportCallback callback) {
        return new ZenEntropyRecipePool(new EntropyRecipePool(new ResourceLocation(id), title,
            callback == null ? null : (recipe, sourceId, mode, inputState, outputState, inputFluid, outputFluid, requiresAdapter) ->
                callback.create(new ZenRecipeBuilder(recipe), sourceId, mode, inputState == null ? null : CraftTweakerMC.getBlockState(inputState), outputState == null ? null : CraftTweakerMC.getBlockState(outputState), inputFluid, outputFluid, requiresAdapter)), revision);
    }
}
