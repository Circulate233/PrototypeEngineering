package com.circulation.prototype_eng.integration.crafttweaker;

import crafttweaker.annotations.ZenRegister;
import stanhebben.zenscript.annotations.ZenClass;

@FunctionalInterface
@ZenRegister
@ZenClass("mods.prototype_eng.MachineEventCallback")
public interface ZenMachineEventCallback {
    void accept(ZenControllerContext controller, String detail);
}
