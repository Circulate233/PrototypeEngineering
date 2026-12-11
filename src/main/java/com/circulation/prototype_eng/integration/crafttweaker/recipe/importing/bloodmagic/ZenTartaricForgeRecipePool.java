package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.bloodmagic;

import com.circulation.prototype_eng.api.recipe.importing.bloodmagic.TartaricForgeRecipePool;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeBuilder;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipePool;
import crafttweaker.annotations.ZenRegister;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

@SuppressWarnings("unused")
@ZenRegister
@ZenClass("mods.prototype_eng.recipe.importing.bloodmagic.TartaricForgeRecipePool")
public final class ZenTartaricForgeRecipePool extends ZenRecipePool {
    private ZenTartaricForgeRecipePool(TartaricForgeRecipePool pool, String revision) {
        super(pool, revision);
    }

    @ZenMethod
    public static ZenTartaricForgeRecipePool create(String id, String title, String revision) {
        return create(id, title, revision, null);
    }

    @ZenMethod
    public static ZenTartaricForgeRecipePool create(String id, String title, String revision, @Nullable ZenTartaricForgeImportCallback callback) {
        return new ZenTartaricForgeRecipePool(new TartaricForgeRecipePool(new ResourceLocation(id), title,
            callback == null ? null : (recipe, sourceId, minimumWill, willDrain) ->
                callback.create(new ZenRecipeBuilder(recipe), sourceId, minimumWill, willDrain)), revision);
    }
}
