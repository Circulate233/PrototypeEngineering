package com.circulation.prototype_eng.integration.crafttweaker;

import crafttweaker.annotations.ZenRegister;
import stanhebben.zenscript.annotations.ZenClass;

@FunctionalInterface
@ZenRegister
@ZenClass("mods.prototype_eng.MachineGuiInfoHandler")
public interface ZenMachineGuiInfoHandler {
    void handle(ZenMachineGuiInfoEvent event);
}
