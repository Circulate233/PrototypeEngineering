package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.enderio;

import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeBuilder;
import crafttweaker.annotations.ZenRegister;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

@FunctionalInterface
@ZenRegister
@ZenClass("mods.prototype_eng.recipe.importing.enderio.EnderIoOnCreate")
public interface ZenEnderIoOnCreate {
    @ZenMethod
    boolean create(ZenRecipeBuilder recipe, ZenEnderIoRecipeDetails details);
}
