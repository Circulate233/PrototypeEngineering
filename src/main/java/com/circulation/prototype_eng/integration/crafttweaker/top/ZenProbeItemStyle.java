package com.circulation.prototype_eng.integration.crafttweaker.top;

import ae2.api.integrations.igtooltip.styles.ItemStyle;
import crafttweaker.annotations.ZenRegister;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

@ZenRegister
@ZenClass("mods.prototype_eng.top.ItemStyle")
@SuppressWarnings("unused")
public final class ZenProbeItemStyle {
    private final ItemStyle value = new ItemStyle();

    @ZenMethod
    public static ZenProbeItemStyle create() {
        return new ZenProbeItemStyle();
    }

    public ItemStyle value() {
        return value;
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
