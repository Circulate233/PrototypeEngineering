package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.botania;

import com.circulation.prototype_eng.api.recipe.importing.botania.TerraPlateRecipePool;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeBuilder;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipePool;
import crafttweaker.annotations.ZenRegister;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

@SuppressWarnings("unused")
@ZenRegister
@ZenClass("mods.prototype_eng.recipe.importing.botania.TerraPlateRecipePool")
public final class ZenTerraPlateRecipePool extends ZenRecipePool {
    private ZenTerraPlateRecipePool(TerraPlateRecipePool pool, String revision) {
        super(pool, revision);
    }

    @ZenMethod
    public static ZenTerraPlateRecipePool create(String id, String title, String revision) {
        return create(id, title, revision, null);
    }

    @ZenMethod
    public static ZenTerraPlateRecipePool create(String id, String title, String revision, @Nullable ZenTerraPlateImportCallback callback) {
        return new ZenTerraPlateRecipePool(new TerraPlateRecipePool(new ResourceLocation(id), title,
            callback == null ? null : (recipe, sourceId, mana) ->
                callback.create(new ZenRecipeBuilder(recipe), sourceId, mana)), revision);
    }
}
