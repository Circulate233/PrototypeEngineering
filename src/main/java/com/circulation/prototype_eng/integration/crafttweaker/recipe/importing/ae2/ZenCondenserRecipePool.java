package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.ae2;

import com.circulation.prototype_eng.api.recipe.importing.ae2.CondenserRecipePool;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeBuilder;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipePool;
import crafttweaker.annotations.ZenRegister;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

@SuppressWarnings("unused")
@ZenRegister
@ZenClass("mods.prototype_eng.recipe.importing.ae2.CondenserRecipePool")
public final class ZenCondenserRecipePool extends ZenRecipePool {
    private ZenCondenserRecipePool(CondenserRecipePool pool, String revision) {
        super(pool, revision);
    }

    @ZenMethod
    public static ZenCondenserRecipePool create(String id, String title, String revision) {
        return create(id, title, revision, null);
    }

    @ZenMethod
    public static ZenCondenserRecipePool create(String id, String title, String revision, @Nullable ZenCondenserImportCallback callback) {
        return new ZenCondenserRecipePool(new CondenserRecipePool(new ResourceLocation(id), title,
            callback == null ? null : (recipe, sourceId, mode, fluidInput, inputAmount) ->
                callback.create(new ZenRecipeBuilder(recipe), sourceId, mode, fluidInput, inputAmount)), revision);
    }
}
