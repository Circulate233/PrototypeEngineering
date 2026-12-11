package com.circulation.prototype_eng.integration.crafttweaker.top;

import crafttweaker.annotations.ZenRegister;
import crafttweaker.api.data.IData;
import stanhebben.zenscript.annotations.ZenClass;

@ZenRegister
@ZenClass("mods.prototype_eng.top.Collector")
@FunctionalInterface
public interface ZenProbeCollector {
    IData collect(ZenProbeCapture context);
}
