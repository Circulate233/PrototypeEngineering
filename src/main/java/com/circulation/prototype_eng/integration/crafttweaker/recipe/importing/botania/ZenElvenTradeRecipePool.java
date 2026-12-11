package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.botania;

import com.circulation.prototype_eng.api.recipe.importing.botania.ElvenTradeRecipePool;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeBuilder;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipePool;
import crafttweaker.annotations.ZenRegister;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

@SuppressWarnings("unused")
@ZenRegister
@ZenClass("mods.prototype_eng.recipe.importing.botania.ElvenTradeRecipePool")
public final class ZenElvenTradeRecipePool extends ZenRecipePool {
    private ZenElvenTradeRecipePool(ElvenTradeRecipePool pool, String revision) {
        super(pool, revision);
    }

    @ZenMethod
    public static ZenElvenTradeRecipePool create(String id, String title, String revision) {
        return create(id, title, revision, null);
    }

    @ZenMethod
    public static ZenElvenTradeRecipePool create(String id, String title, String revision, @Nullable ZenElvenTradeImportCallback callback) {
        return new ZenElvenTradeRecipePool(new ElvenTradeRecipePool(new ResourceLocation(id), title,
            callback == null ? null : (recipe, sourceId, mana) ->
                callback.create(new ZenRecipeBuilder(recipe), sourceId, mana)), revision);
    }
}
