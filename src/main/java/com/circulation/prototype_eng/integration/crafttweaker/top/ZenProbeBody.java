package com.circulation.prototype_eng.integration.crafttweaker.top;

import crafttweaker.annotations.ZenRegister;
import stanhebben.zenscript.annotations.ZenClass;

@ZenRegister
@ZenClass("mods.prototype_eng.top.Body")
@FunctionalInterface
public interface ZenProbeBody {
    void build(ZenProbeContext context, ZenProbeBuilder builder);
}
