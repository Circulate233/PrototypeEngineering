package com.circulation.prototype_eng.integration.crafttweaker;

import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeEventContext;
import crafttweaker.annotations.ZenRegister;
import stanhebben.zenscript.annotations.ZenClass;

@FunctionalInterface
@ZenRegister
@ZenClass("mods.prototype_eng.ExecutionCallback")
public interface ZenExecutionCallback {
    void accept(ZenRecipeEventContext process, String reason, String[] arguments);
}
