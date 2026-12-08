package com.circulation.prototype_eng.integration.crafttweaker.top;

import crafttweaker.annotations.ZenRegister;
import stanhebben.zenscript.annotations.*;
import ae2.api.integrations.igtooltip.styles.*;

@ZenRegister
@ZenClass("mods.prototype_eng.top.EntityStyle")
@SuppressWarnings("unused")
public final class ZenProbeEntityStyle {
    private final EntityStyle value = new EntityStyle();

    public EntityStyle value() {
        return value;
    }

    @ZenMethod
    public static ZenProbeEntityStyle create() {
        return new ZenProbeEntityStyle();
    }

    @ZenMethod
    public ZenProbeEntityStyle width(int option) {
        value.width(option);
        return this;
    }

    @ZenMethod
    public ZenProbeEntityStyle height(int option) {
        value.height(option);
        return this;
    }

    @ZenMethod
    public ZenProbeEntityStyle scale(float option) {
        value.scale(option);
        return this;
    }
}
