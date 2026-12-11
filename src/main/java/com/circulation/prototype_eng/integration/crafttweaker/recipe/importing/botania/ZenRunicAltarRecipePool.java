package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.botania;

import com.circulation.prototype_eng.api.recipe.importing.botania.RunicAltarRecipePool;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeBuilder;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipePool;
import crafttweaker.annotations.ZenRegister;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

@SuppressWarnings("unused")
@ZenRegister
@ZenClass("mods.prototype_eng.recipe.importing.botania.RunicAltarRecipePool")
public final class ZenRunicAltarRecipePool extends ZenRecipePool {
    private ZenRunicAltarRecipePool(RunicAltarRecipePool pool, String revision) {
        super(pool, revision);
    }

    @ZenMethod
    public static ZenRunicAltarRecipePool create(String id, String title, String revision) {
        return create(id, title, revision, null);
    }

    @ZenMethod
    public static ZenRunicAltarRecipePool create(String id, String title, String revision, @Nullable ZenRunicAltarImportCallback callback) {
        return new ZenRunicAltarRecipePool(new RunicAltarRecipePool(new ResourceLocation(id), title,
            callback == null ? null : (recipe, sourceId, mana, returnsRunes) ->
                callback.create(new ZenRecipeBuilder(recipe), sourceId, mana, returnsRunes)), revision);
    }
}
