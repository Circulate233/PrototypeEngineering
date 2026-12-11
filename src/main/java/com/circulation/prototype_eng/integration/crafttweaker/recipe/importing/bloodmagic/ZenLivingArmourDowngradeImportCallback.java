package com.circulation.prototype_eng.integration.crafttweaker.recipe.importing.bloodmagic;

import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeBuilder;
import crafttweaker.annotations.ZenRegister;
import crafttweaker.api.item.IItemStack;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

@FunctionalInterface
@ZenRegister
@ZenClass("mods.prototype_eng.recipe.importing.bloodmagic.LivingArmourDowngradeOnCreate")
public interface ZenLivingArmourDowngradeImportCallback {
    @ZenMethod
    boolean create(ZenRecipeBuilder recipe, String sourceId, String upgradeId, int level, int upgradeCost, IItemStack key);
}
