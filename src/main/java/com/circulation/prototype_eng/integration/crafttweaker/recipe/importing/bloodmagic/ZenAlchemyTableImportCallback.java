package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.bloodmagic;

import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeBuilder;
import crafttweaker.annotations.ZenRegister;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

@FunctionalInterface
@ZenRegister
@ZenClass("mods.prototype_eng.recipe.importing.bloodmagic.AlchemyTableOnCreate")
public interface ZenAlchemyTableImportCallback {
    @ZenMethod
    boolean create(ZenRecipeBuilder recipe, String sourceId, int minimumOrbTier, int lifeEssence, int durationTicks, String nativeRecipeClass, boolean requiresAdapter);
}
