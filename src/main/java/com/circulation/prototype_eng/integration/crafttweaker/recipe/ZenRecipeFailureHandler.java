package com.circulation.prototype_eng.integration.crafttweaker.recipe;

import crafttweaker.annotations.ZenRegister;
import stanhebben.zenscript.annotations.ZenClass;

@FunctionalInterface
@ZenRegister
@ZenClass("mods.prototype_eng.recipe.FailureHandler")
public interface ZenRecipeFailureHandler {
    ZenProcessResult handle(ZenRecipeFailureEvent event);
}
