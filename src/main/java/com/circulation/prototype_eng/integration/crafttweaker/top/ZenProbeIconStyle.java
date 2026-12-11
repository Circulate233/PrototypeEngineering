package com.circulation.prototype_eng.integration.crafttweaker.top;

import ae2.api.integrations.igtooltip.styles.IconStyle;
import crafttweaker.annotations.ZenRegister;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

@ZenRegister
@ZenClass("mods.prototype_eng.top.IconStyle")
@SuppressWarnings("unused")
public final class ZenProbeIconStyle {
    private final IconStyle value = new IconStyle();

    @ZenMethod
    public static ZenProbeIconStyle create() {
        return new ZenProbeIconStyle();
    }

    public IconStyle value() {
        return value;
    }

    @ZenMethod
    public ZenProbeIconStyle width(int option) {
        value.width(option);
        return this;
    }

    @ZenMethod
    public ZenProbeIconStyle height(int option) {
        value.height(option);
        return this;
    }

    @ZenMethod
    public ZenProbeIconStyle textureWidth(int option) {
        value.textureWidth(option);
        return this;
    }

    @ZenMethod
    public ZenProbeIconStyle textureHeight(int option) {
        value.textureHeight(option);
        return this;
    }
}
