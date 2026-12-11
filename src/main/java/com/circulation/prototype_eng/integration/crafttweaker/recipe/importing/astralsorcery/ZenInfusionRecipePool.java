package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.astralsorcery;

import com.circulation.prototype_eng.api.recipe.importing.astralsorcery.InfusionRecipePool;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeBuilder;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipePool;
import crafttweaker.annotations.ZenRegister;
import crafttweaker.api.minecraft.CraftTweakerMC;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

@ZenRegister
@ZenClass("mods.prototype_eng.recipe.importing.astralsorcery.InfusionRecipePool")
public final class ZenInfusionRecipePool extends ZenRecipePool {
    private ZenInfusionRecipePool(InfusionRecipePool pool, String revision) {
        super(pool, revision);
    }

    @ZenMethod
    public static ZenInfusionRecipePool create(String id, String title, String revision) {
        return create(id, title, revision, null);
    }

    @ZenMethod
    public static ZenInfusionRecipePool create(String id, String title, String revision, @Nullable ZenAstralImportCallback callback) {
        return new ZenInfusionRecipePool(new InfusionRecipePool(new ResourceLocation(id), title,
            callback == null ? null : (recipe, source) -> callback.create(new ZenRecipeBuilder(recipe), source)), revision);
    }

    @ZenMethod
    public static ZenInfusionRecipePool createWithDetails(String id, String title, String revision, ZenInfusionImportCallback callback) {
        return new ZenInfusionRecipePool(InfusionRecipePool.withDetails(new ResourceLocation(id), title,
            (recipe, source, poolCount, consumptionChance, consumeMultiple, acceptsChalice, preview, requiresAdapter) ->
                callback.create(new ZenRecipeBuilder(recipe), source, poolCount, consumptionChance, consumeMultiple, acceptsChalice, preview.isEmpty() ? null : CraftTweakerMC.getIItemStack(preview), requiresAdapter)), revision);
    }
}
