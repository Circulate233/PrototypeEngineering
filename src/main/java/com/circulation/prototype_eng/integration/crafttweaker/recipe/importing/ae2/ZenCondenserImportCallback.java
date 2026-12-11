package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.ae2;

import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeBuilder;
import crafttweaker.annotations.ZenRegister;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

@FunctionalInterface
@ZenRegister
@ZenClass("mods.prototype_eng.recipe.importing.ae2.CondenserOnCreate")
public interface ZenCondenserImportCallback {
    @ZenMethod
    boolean create(ZenRecipeBuilder recipe, String sourceId, String mode, boolean fluidInput, long inputAmount);
}
