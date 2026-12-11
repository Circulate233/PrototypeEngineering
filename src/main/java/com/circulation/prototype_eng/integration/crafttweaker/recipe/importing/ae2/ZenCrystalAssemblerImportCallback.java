package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.ae2;

import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeBuilder;
import crafttweaker.annotations.ZenRegister;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

@FunctionalInterface
@ZenRegister
@ZenClass("mods.prototype_eng.recipe.importing.ae2.CrystalAssemblerOnCreate")
public interface ZenCrystalAssemblerImportCallback {
    @ZenMethod
    boolean create(ZenRecipeBuilder recipe, String sourceId, String fluidId, long fluidAmount, int[] itemAmounts, long energyFePerTick);
}
