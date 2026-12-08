package com.circulation.prototype_eng.integration.crafttweaker.top;

import crafttweaker.annotations.ZenRegister;
import stanhebben.zenscript.annotations.*;
import ae2.api.integrations.igtooltip.styles.*;

import java.util.Locale;

@ZenRegister
@ZenClass("mods.prototype_eng.top.LayoutStyle")
@SuppressWarnings("unused")
public final class ZenProbeLayoutStyle {
    private final LayoutStyle value = new LayoutStyle();

    public LayoutStyle value() {
        return value;
    }

    @ZenMethod
    public static ZenProbeLayoutStyle create() {
        return new ZenProbeLayoutStyle();
    }

    @ZenMethod
    public ZenProbeLayoutStyle borderColor(int option) {
        value.borderColor(option);
        return this;
    }

    @ZenMethod
    public ZenProbeLayoutStyle spacing(int option) {
        value.spacing(option);
        return this;
    }

    @ZenMethod
    public ZenProbeLayoutStyle alignment(String option) {
        value.alignment(Alignment.valueOf(option.toUpperCase(Locale.ROOT)));
        return this;
    }

    @ZenMethod
    public ZenProbeLayoutStyle noBorder() {
        value.borderColor(null);
        return this;
    }
}
