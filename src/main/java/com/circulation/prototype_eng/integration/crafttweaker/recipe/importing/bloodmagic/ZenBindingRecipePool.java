package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.bloodmagic;

import com.circulation.prototype_eng.api.recipe.importing.bloodmagic.BindingRecipePool;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeBuilder;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipePool;
import crafttweaker.annotations.ZenRegister;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

@SuppressWarnings("unused")
@ZenRegister
@ZenClass("mods.prototype_eng.recipe.importing.bloodmagic.BindingRecipePool")
public final class ZenBindingRecipePool extends ZenRecipePool {
    private ZenBindingRecipePool(BindingRecipePool pool, String revision) {
        super(pool, revision);
    }

    @ZenMethod
    public static ZenBindingRecipePool create(String id, String title, String revision) {
        return create(id, title, revision, null);
    }

    @ZenMethod
    public static ZenBindingRecipePool create(String id, String title, String revision, @Nullable ZenBindingImportCallback callback) {
        return new ZenBindingRecipePool(new BindingRecipePool(new ResourceLocation(id), title,
            callback == null ? null : (recipe, sourceId, durationTicks, circleTexture, effectId) ->
                callback.create(new ZenRecipeBuilder(recipe), sourceId, durationTicks, circleTexture, effectId)), revision);
    }
}
