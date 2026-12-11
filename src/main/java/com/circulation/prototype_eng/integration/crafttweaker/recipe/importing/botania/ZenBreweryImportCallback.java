package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.botania;

import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeBuilder;
import crafttweaker.annotations.ZenRegister;
import crafttweaker.api.item.IItemStack;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

@FunctionalInterface
@ZenRegister
@ZenClass("mods.prototype_eng.recipe.importing.botania.BreweryOnCreate")
public interface ZenBreweryImportCallback {
    @ZenMethod
    boolean create(ZenRecipeBuilder recipe, String sourceId, String brewId, int baseMana, int mana, IItemStack container);
}
