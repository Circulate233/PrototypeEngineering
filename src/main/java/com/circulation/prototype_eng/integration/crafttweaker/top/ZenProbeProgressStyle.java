package com.circulation.prototype_eng.integration.crafttweaker.top;

import ae2.api.integrations.igtooltip.styles.NumberFormat;
import ae2.api.integrations.igtooltip.styles.ProgressStyle;
import crafttweaker.annotations.ZenRegister;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

import java.util.Locale;

@ZenRegister
@ZenClass("mods.prototype_eng.top.ProgressStyle")
@SuppressWarnings("unused")
public final class ZenProbeProgressStyle {
    private final ProgressStyle value = new ProgressStyle();

    @ZenMethod
    public static ZenProbeProgressStyle create() {
        return new ZenProbeProgressStyle();
    }

    public ProgressStyle value() {
        return value;
    }

    @ZenMethod
    public ZenProbeProgressStyle width(int option) {
        value.width(option);
        return this;
    }

    @ZenMethod
    public ZenProbeProgressStyle height(int option) {
        value.height(option);
        return this;
    }

    @ZenMethod
    public ZenProbeProgressStyle borderColor(int option) {
        value.borderColor(option);
        return this;
    }

    @ZenMethod
    public ZenProbeProgressStyle backgroundColor(int option) {
        value.backgroundColor(option);
        return this;
    }

    @ZenMethod
    public ZenProbeProgressStyle filledColor(int option) {
        value.filledColor(option);
        return this;
    }

    @ZenMethod
    public ZenProbeProgressStyle alternateFilledColor(int option) {
        value.alternateFilledColor(option);
        return this;
    }

    @ZenMethod
    public ZenProbeProgressStyle showText(boolean option) {
        value.showText(option);
        return this;
    }

    @ZenMethod
    public ZenProbeProgressStyle numberFormat(String option) {
        value.numberFormat(NumberFormat.valueOf(option.toUpperCase(Locale.ROOT)));
        return this;
    }

    @ZenMethod
    public ZenProbeProgressStyle prefix(String option) {
        value.prefix(option);
        return this;
    }

    @ZenMethod
    public ZenProbeProgressStyle suffix(String option) {
        value.suffix(option);
        return this;
    }

    @ZenMethod
    public ZenProbeProgressStyle lifeBar(boolean option) {
        value.lifeBar(option);
        return this;
    }

    @ZenMethod
    public ZenProbeProgressStyle armorBar(boolean option) {
        value.armorBar(option);
        return this;
    }
}
