package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.botania;

import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeBuilder;
import crafttweaker.annotations.ZenRegister;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

@FunctionalInterface
@ZenRegister
@ZenClass("mods.prototype_eng.recipe.importing.botania.MarimorphosisOnCreate")
public interface ZenMarimorphosisImportCallback {
    @ZenMethod
    boolean create(ZenRecipeBuilder recipe, String sourceId, int mana, int durationTicks, String[] favoredBiomeTypes);
}
