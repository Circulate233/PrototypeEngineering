package com.circulation.prototype_eng.integration.crafttweaker;

import crafttweaker.annotations.ZenRegister;
import stanhebben.zenscript.annotations.ZenClass;

@ZenRegister
@ZenClass("mods.prototype_eng.ControllerInventoryCallback")
@FunctionalInterface
public interface ZenControllerInventoryCallback {
    void accept(ZenControllerContext controller, ZenResourceKey key, long amount, int slot);
}
