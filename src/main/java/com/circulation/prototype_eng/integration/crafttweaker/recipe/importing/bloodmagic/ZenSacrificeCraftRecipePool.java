package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.bloodmagic;

import com.circulation.prototype_eng.api.recipe.importing.bloodmagic.SacrificeCraftRecipePool;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeBuilder;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipePool;
import crafttweaker.annotations.ZenRegister;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

@SuppressWarnings("unused")
@ZenRegister
@ZenClass("mods.prototype_eng.recipe.importing.bloodmagic.SacrificeCraftRecipePool")
public final class ZenSacrificeCraftRecipePool extends ZenRecipePool {
    private ZenSacrificeCraftRecipePool(SacrificeCraftRecipePool pool, String revision) {
        super(pool, revision);
    }

    @ZenMethod
    public static ZenSacrificeCraftRecipePool create(String id, String title, String revision) {
        return create(id, title, revision, null);
    }

    @ZenMethod
    public static ZenSacrificeCraftRecipePool create(String id, String title, String revision, @Nullable ZenSacrificeCraftImportCallback callback) {
        return new ZenSacrificeCraftRecipePool(new SacrificeCraftRecipePool(new ResourceLocation(id), title,
            callback == null ? null : (recipe, sourceId, healthRequired) ->
                callback.create(new ZenRecipeBuilder(recipe), sourceId, healthRequired)), revision);
    }
}
