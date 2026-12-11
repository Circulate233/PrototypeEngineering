package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.ae2;

import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeBuilder;
import crafttweaker.annotations.ZenRegister;
import crafttweaker.api.block.IBlockState;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

@FunctionalInterface
@ZenRegister
@ZenClass("mods.prototype_eng.recipe.importing.ae2.CrystalFixerOnCreate")
public interface ZenCrystalFixerImportCallback {
    @ZenMethod
    boolean create(ZenRecipeBuilder recipe, String sourceId, IBlockState inputState, IBlockState outputState, int fuelAmount, double successPercent, long energyFe);
}
