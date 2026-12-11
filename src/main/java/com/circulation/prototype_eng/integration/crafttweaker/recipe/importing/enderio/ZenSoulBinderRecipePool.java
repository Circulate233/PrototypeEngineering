package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.enderio;

import com.circulation.prototype_eng.api.recipe.importing.enderio.SoulBinderRecipePool;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeBuilder;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipePool;
import crafttweaker.annotations.ZenRegister;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

@SuppressWarnings("unused")
@ZenRegister
@ZenClass("mods.prototype_eng.recipe.importing.enderio.SoulBinderRecipePool")
public final class ZenSoulBinderRecipePool extends ZenRecipePool {
    private ZenSoulBinderRecipePool(SoulBinderRecipePool pool, String revision) {
        super(pool, revision);
    }

    @ZenMethod
    public static ZenSoulBinderRecipePool create(String id, String title, String revision) {
        return create(id, title, revision, null);
    }

    @ZenMethod
    public static ZenSoulBinderRecipePool create(String id, String title, String revision, @Nullable ZenSoulBinderOnCreate callback) {
        return new ZenSoulBinderRecipePool(new SoulBinderRecipePool(new ResourceLocation(id), title,
            callback == null ? null : (recipe, details, xpPointCost) ->
                callback.create(new ZenRecipeBuilder(recipe), new ZenEnderIoRecipeDetails(details), xpPointCost)), revision);
    }
}
