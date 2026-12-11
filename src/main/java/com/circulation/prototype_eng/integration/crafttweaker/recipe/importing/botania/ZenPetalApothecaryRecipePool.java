package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.botania;

import com.circulation.prototype_eng.api.recipe.importing.botania.PetalApothecaryRecipePool;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeBuilder;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipePool;
import crafttweaker.annotations.ZenRegister;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

@SuppressWarnings("unused")
@ZenRegister
@ZenClass("mods.prototype_eng.recipe.importing.botania.PetalApothecaryRecipePool")
public final class ZenPetalApothecaryRecipePool extends ZenRecipePool {
    private ZenPetalApothecaryRecipePool(PetalApothecaryRecipePool pool, String revision) {
        super(pool, revision);
    }

    @ZenMethod
    public static ZenPetalApothecaryRecipePool create(String id, String title, String revision) {
        return create(id, title, revision, null);
    }

    @ZenMethod
    public static ZenPetalApothecaryRecipePool create(String id, String title, String revision, @Nullable ZenPetalApothecaryImportCallback callback) {
        return new ZenPetalApothecaryRecipePool(new PetalApothecaryRecipePool(new ResourceLocation(id), title,
            callback == null ? null : (recipe, sourceId, water) ->
                callback.create(new ZenRecipeBuilder(recipe), sourceId, water)), revision);
    }
}
