package com.circulation.prototype_eng.integration.crafttweaker.recipe;

import crafttweaker.annotations.ZenRegister;
import stanhebben.zenscript.annotations.ZenClass;

@ZenRegister
@ZenClass("mods.prototype_eng.recipe.InventoryCheck")
@FunctionalInterface
public interface ZenInventoryCheck {
    boolean available(ZenResource[] inventory, int parallelism);
}
