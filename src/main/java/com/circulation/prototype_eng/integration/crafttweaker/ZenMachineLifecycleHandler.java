package com.circulation.prototype_eng.integration.crafttweaker;

import crafttweaker.annotations.ZenRegister;
import stanhebben.zenscript.annotations.ZenClass;

@FunctionalInterface
@ZenRegister
@ZenClass("mods.prototype_eng.MachineLifecycleHandler")
public interface ZenMachineLifecycleHandler {
    void handle(ZenMachineLifecycleEvent event);
}
