package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.bloodmagic;

import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeBuilder;
import crafttweaker.annotations.ZenRegister;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

@FunctionalInterface
@ZenRegister
@ZenClass("mods.prototype_eng.recipe.importing.bloodmagic.TartaricForgeOnCreate")
public interface ZenTartaricForgeImportCallback {
    @ZenMethod
    boolean create(ZenRecipeBuilder recipe, String sourceId, double minimumWill, double willDrain);
}
