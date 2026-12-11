package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.botania;

import com.circulation.prototype_eng.api.recipe.importing.botania.MarimorphosisRecipePool;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeBuilder;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipePool;
import crafttweaker.annotations.ZenRegister;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

@SuppressWarnings("unused")
@ZenRegister
@ZenClass("mods.prototype_eng.recipe.importing.botania.MarimorphosisRecipePool")
public final class ZenMarimorphosisRecipePool extends ZenRecipePool {
    private ZenMarimorphosisRecipePool(MarimorphosisRecipePool pool, String revision) {
        super(pool, revision);
    }

    @ZenMethod
    public static ZenMarimorphosisRecipePool create(String id, String title, String revision) {
        return create(id, title, revision, null);
    }

    @ZenMethod
    public static ZenMarimorphosisRecipePool create(String id, String title, String revision, @Nullable ZenMarimorphosisImportCallback callback) {
        return new ZenMarimorphosisRecipePool(new MarimorphosisRecipePool(new ResourceLocation(id), title,
            callback == null ? null : (recipe, sourceId, mana, durationTicks, favoredBiomeTypes) ->
                callback.create(new ZenRecipeBuilder(recipe), sourceId, mana, durationTicks, favoredBiomeTypes)), revision);
    }
}
