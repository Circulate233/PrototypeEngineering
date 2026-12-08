package com.circulation.prototype_eng.integration.crafttweaker.top;

import crafttweaker.annotations.ZenRegister;
import stanhebben.zenscript.annotations.*;
import ae2.api.integrations.igtooltip.styles.*;

@ZenRegister
@ZenClass("mods.prototype_eng.top.ItemStyle")
@SuppressWarnings("unused")
public final class ZenProbeItemStyle {
    private final ItemStyle value = new ItemStyle();

    public ItemStyle value() {
        return value;
    }

    @ZenMethod
    public static ZenProbeItemStyle create() {
        return new ZenProbeItemStyle();
    }

    @ZenMethod
    public ZenProbeItemStyle width(int option) {
        value.width(option);
        return this;
    }

    @ZenMethod
    public ZenProbeItemStyle height(int option) {
        value.height(option);
        return this;
    }
}
