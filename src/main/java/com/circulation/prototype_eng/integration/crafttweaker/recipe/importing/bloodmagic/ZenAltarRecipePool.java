package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.bloodmagic;

import com.circulation.prototype_eng.api.recipe.importing.bloodmagic.AltarRecipePool;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeBuilder;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipePool;
import crafttweaker.annotations.ZenRegister;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

@ZenRegister
@ZenClass("mods.prototype_eng.recipe.importing.bloodmagic.AltarRecipePool")
public final class ZenAltarRecipePool extends ZenRecipePool {
    private ZenAltarRecipePool(AltarRecipePool pool, String revision) {
        super(pool, revision);
    }

    @ZenMethod
    public static ZenAltarRecipePool create(String id, String title, String revision) {
        return create(id, title, revision, null);
    }

    @ZenMethod
    public static ZenAltarRecipePool create(String id, String title, String revision, @Nullable ZenAltarImportCallback callback) {
        return new ZenAltarRecipePool(new AltarRecipePool(new ResourceLocation(id), title,
            callback == null ? null : (recipe, sourceId, minimumTier, lifeEssence, consumptionPerTick, drainPerTick) ->
                callback.create(new ZenRecipeBuilder(recipe), sourceId, minimumTier, lifeEssence, consumptionPerTick, drainPerTick)), revision);
    }
}
