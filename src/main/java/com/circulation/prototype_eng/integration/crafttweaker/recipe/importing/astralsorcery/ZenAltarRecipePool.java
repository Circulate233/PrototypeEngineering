package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.astralsorcery;

import com.circulation.prototype_eng.api.recipe.importing.astralsorcery.AltarRecipePool;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeBuilder;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipePool;
import crafttweaker.annotations.ZenRegister;
import crafttweaker.api.minecraft.CraftTweakerMC;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

@ZenRegister
@ZenClass("mods.prototype_eng.recipe.importing.astralsorcery.AltarRecipePool")
public final class ZenAltarRecipePool extends ZenRecipePool {
    private ZenAltarRecipePool(AltarRecipePool pool, String revision) {
        super(pool, revision);
    }

    @ZenMethod
    public static ZenAltarRecipePool create(String id, String title, String revision) {
        return create(id, title, revision, null);
    }

    @ZenMethod
    public static ZenAltarRecipePool create(String id, String title, String revision, @Nullable ZenAstralImportCallback callback) {
        return new ZenAltarRecipePool(new AltarRecipePool(new ResourceLocation(id), title,
            callback == null ? null : (recipe, source) -> callback.create(new ZenRecipeBuilder(recipe), source)), revision);
    }

    @ZenMethod
    public static ZenAltarRecipePool createWithDetails(String id, String title, String revision, ZenAltarImportCallback callback) {
        return new ZenAltarRecipePool(AltarRecipePool.withDetails(new ResourceLocation(id), title,
            (recipe, source, tier, starlight, nighttime, focus, upgradeTo, preview, requiresAdapter) ->
                callback.create(new ZenRecipeBuilder(recipe), source, tier, starlight, nighttime, focus, upgradeTo, preview.isEmpty() ? null : CraftTweakerMC.getIItemStack(preview), requiresAdapter)), revision);
    }
}
