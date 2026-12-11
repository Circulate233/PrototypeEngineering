package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.enderio;

import com.circulation.prototype_eng.api.recipe.importing.enderio.LavaGeneratorRecipePool;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeBuilder;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipePool;
import crafttweaker.annotations.ZenRegister;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

@SuppressWarnings("unused")
@ZenRegister
@ZenClass("mods.prototype_eng.recipe.importing.enderio.LavaGeneratorRecipePool")
public final class ZenLavaGeneratorRecipePool extends ZenRecipePool {
    private ZenLavaGeneratorRecipePool(LavaGeneratorRecipePool pool, String revision) {
        super(pool, revision);
    }

    @ZenMethod
    public static ZenLavaGeneratorRecipePool create(String id, String title, String revision) {
        return create(id, title, revision, null);
    }

    @ZenMethod
    public static ZenLavaGeneratorRecipePool create(String id, String title, String revision, @Nullable ZenEnderIoOnCreate callback) {
        return new ZenLavaGeneratorRecipePool(new LavaGeneratorRecipePool(new ResourceLocation(id), title,
            callback == null ? null : (recipe, details) ->
                callback.create(new ZenRecipeBuilder(recipe), new ZenEnderIoRecipeDetails(details))), revision);
    }
}
