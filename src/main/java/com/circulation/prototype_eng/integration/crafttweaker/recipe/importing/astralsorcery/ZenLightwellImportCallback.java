package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.astralsorcery;

import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeBuilder;
import crafttweaker.annotations.ZenRegister;
import crafttweaker.api.item.IItemStack;
import crafttweaker.api.liquid.ILiquidStack;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

@FunctionalInterface
@ZenRegister
@ZenClass("mods.prototype_eng.recipe.importing.astralsorcery.LightwellOnCreate")
public interface ZenLightwellImportCallback {
    @ZenMethod
    boolean create(ZenRecipeBuilder recipe, String sourceId, IItemStack catalyst, ILiquidStack fluid, float productionMultiplier, float shatterMultiplier, int color);
}
