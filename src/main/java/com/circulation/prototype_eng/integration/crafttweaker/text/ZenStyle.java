package com.circulation.prototype_eng.integration.crafttweaker.text;

import crafttweaker.annotations.ZenRegister;
import net.minecraft.util.text.Style;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.event.ClickEvent;
import net.minecraft.util.text.event.HoverEvent;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenGetter;
import stanhebben.zenscript.annotations.ZenMethod;

import java.util.Locale;

@ZenRegister
@ZenClass("mods.prototype_eng.text.Style")
@SuppressWarnings("unused")
public final class ZenStyle {
    private final Style style;

    public ZenStyle(Style style) {
        this.style = style.createDeepCopy();
    }

    @ZenMethod
    public static ZenStyle create() {
        return new ZenStyle(new Style());
    }

    public Style value() {
        return style.createDeepCopy();
    }

    @ZenGetter("color")
    public String color() {
        return style.getColor() == null ? "" : style.getColor().name();
    }

    @ZenGetter("bold")
    public boolean bold() {
        return style.getBold();
    }

    @ZenGetter("italic")
    public boolean italic() {
        return style.getItalic();
    }

    @ZenGetter("underlined")
    public boolean underlined() {
        return style.getUnderlined();
    }

    @ZenGetter("strikethrough")
    public boolean strikethrough() {
        return style.getStrikethrough();
    }

    @ZenGetter("obfuscated")
    public boolean obfuscated() {
        return style.getObfuscated();
    }

    @ZenGetter("insertion")
    public String insertion() {
        return style.getInsertion() == null ? "" : style.getInsertion();
    }

    @ZenGetter("clickAction")
    public String clickAction() {
        return style.getClickEvent() == null ? "" : style.getClickEvent().getAction().name();
    }

    @ZenGetter("clickValue")
    public String clickValue() {
        return style.getClickEvent() == null ? "" : style.getClickEvent().getValue();
    }

    @ZenGetter("hoverAction")
    public String hoverAction() {
        return style.getHoverEvent() == null ? "" : style.getHoverEvent().getAction().name();
    }

    @ZenGetter("hoverValue")
    public ZenText hoverValue() {
        if (style.getHoverEvent() == null) throw new IllegalStateException("Style has no hover event");
        return new ZenText(style.getHoverEvent().getValue());
    }

    @ZenMethod
    public ZenStyle withColor(String value) {
        var next = value();
        next.setColor(value.isEmpty() ? null : TextFormatting.valueOf(value.toUpperCase(Locale.ROOT)));
        return new ZenStyle(next);
    }

    @ZenMethod
    public ZenStyle withBold(boolean value) {
        var next = value();
        next.setBold(value);
        return new ZenStyle(next);
    }

    @ZenMethod
    public ZenStyle withItalic(boolean value) {
        var next = value();
        next.setItalic(value);
        return new ZenStyle(next);
    }

    @ZenMethod
    public ZenStyle withUnderlined(boolean value) {
        var next = value();
        next.setUnderlined(value);
        return new ZenStyle(next);
    }

    @ZenMethod
    public ZenStyle withStrikethrough(boolean value) {
        var next = value();
        next.setStrikethrough(value);
        return new ZenStyle(next);
    }

    @ZenMethod
    public ZenStyle withObfuscated(boolean value) {
        var next = value();
        next.setObfuscated(value);
        return new ZenStyle(next);
    }

    @ZenMethod
    public ZenStyle withInsertion(String value) {
        var next = value();
        next.setInsertion(value);
        return new ZenStyle(next);
    }

    @ZenMethod
    public ZenStyle withClick(String action, String value) {
        var next = value();
        next.setClickEvent(new ClickEvent(ClickEvent.Action.valueOf(action.toUpperCase(Locale.ROOT)), value));
        return new ZenStyle(next);
    }

    @ZenMethod
    public ZenStyle withoutClick() {
        var next = value();
        next.setClickEvent(null);
        return new ZenStyle(next);
    }

    @ZenMethod
    public ZenStyle withHover(String action, ZenText value) {
        var next = value();
        next.setHoverEvent(new HoverEvent(HoverEvent.Action.valueOf(action.toUpperCase(Locale.ROOT)), value.value()));
        return new ZenStyle(next);
    }

    @ZenMethod
    public ZenStyle withoutHover() {
        var next = value();
        next.setHoverEvent(null);
        return new ZenStyle(next);
    }

    @ZenMethod
    public ZenStyle parent(ZenStyle value) {
        var next = value();
        next.setParentStyle(value.value());
        return new ZenStyle(next);
    }
}
