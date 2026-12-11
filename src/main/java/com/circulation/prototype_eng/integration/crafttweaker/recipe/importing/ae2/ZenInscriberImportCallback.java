package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.ae2;

import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeBuilder;
import crafttweaker.annotations.ZenRegister;
import crafttweaker.api.item.IItemStack;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

@FunctionalInterface
@ZenRegister
@ZenClass("mods.prototype_eng.recipe.importing.ae2.InscriberOnCreate")
public interface ZenInscriberImportCallback {
    @ZenMethod
    boolean create(ZenRecipeBuilder recipe, String sourceId, String mode, long energyFePerTick, IItemStack[] top, IItemStack[] middle, IItemStack[] bottom);
}
