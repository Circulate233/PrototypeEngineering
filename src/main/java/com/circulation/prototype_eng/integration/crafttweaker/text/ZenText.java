package com.circulation.prototype_eng.integration.crafttweaker.text;

import ae2.text.ICustomTextComponent;
import ae2.text.TextComponentItemStack;
import crafttweaker.annotations.ZenRegister;
import crafttweaker.api.data.IData;
import crafttweaker.api.item.IItemStack;
import crafttweaker.api.minecraft.CraftTweakerMC;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.Style;
import net.minecraft.util.text.TextComponentKeybind;
import net.minecraft.util.text.TextComponentScore;
import net.minecraft.util.text.TextComponentSelector;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.event.ClickEvent;
import net.minecraft.util.text.event.HoverEvent;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenGetter;
import stanhebben.zenscript.annotations.ZenMethod;

import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;

@ZenRegister
@ZenClass("mods.prototype_eng.text.Text")
@SuppressWarnings("unused")
public final class ZenText {
    private final ITextComponent component;

    public ZenText(ITextComponent component) {
        this.component = Objects.requireNonNull(component).createCopy();
    }

    @ZenMethod
    public static ZenText item(IItemStack item) {
        return new ZenText(TextComponentItemStack.of(CraftTweakerMC.getItemStack(item)));
    }

    @ZenMethod
    public static ZenText literal(String value) {
        return new ZenText(new TextComponentString(value));
    }

    @ZenMethod
    public static ZenText translate(String key, String[] arguments) {
        return new ZenText(new TextComponentTranslation(key, (Object[]) arguments));
    }

    @ZenMethod
    public static ZenText translate(String key) {
        return translate(key, new String[0]);
    }

    @ZenMethod
    public static ZenText translateComponents(String key, ZenText[] arguments) {
        var components = new Object[arguments.length];
        for (int i = 0; i < arguments.length; i++) components[i] = arguments[i].value();
        return new ZenText(new TextComponentTranslation(key, components));
    }

    @ZenMethod
    public static ZenText score(String name, String objective) {
        return new ZenText(new TextComponentScore(name, objective));
    }

    @ZenMethod
    public static ZenText selector(String selector) {
        return new ZenText(new TextComponentSelector(selector));
    }

    @ZenMethod
    public static ZenText keybind(String key) {
        return new ZenText(new TextComponentKeybind(key));
    }

    @ZenMethod
    public static ZenText fromJson(String json) {
        return new ZenText(Objects.requireNonNull(ITextComponent.Serializer.jsonToComponent(json), "Text JSON"));
    }

    public ITextComponent value() {
        return component.createCopy();
    }

    @ZenGetter("customType")
    public String customType() {
        return component instanceof ICustomTextComponent custom ? custom.getTypeId() : "";
    }

    @ZenGetter("customJson")
    public String customJson() {
        if (!(component instanceof ICustomTextComponent custom))
            throw new IllegalStateException("Text is not a custom component");
        return custom.writeJson().toString();
    }

    @ZenGetter("customData")
    public IData customData() {
        if (!(component instanceof ScriptTextComponent custom))
            throw new IllegalStateException("Text is not a script-defined custom component");
        return custom.data();
    }

    @ZenGetter("style")
    public ZenStyle style() {
        return new ZenStyle(component.getStyle());
    }

    @ZenMethod
    public ZenText withStyle(ZenStyle style) {
        var next = value();
        next.setStyle(style.value());
        return new ZenText(next);
    }

    @ZenMethod
    public ZenText withScoreValue(String score) {
        var next = value();
        if (!(next instanceof TextComponentScore value))
            throw new IllegalStateException("Text is not a score component");
        value.setValue(score);
        return new ZenText(next);
    }

    @ZenMethod
    public String toJson() {
        return ITextComponent.Serializer.componentToJson(component);
    }

    @ZenGetter("plain")
    public String plain() {
        return component.getUnformattedText();
    }

    @ZenGetter("formatted")
    public String formatted() {
        return component.getFormattedText();
    }

    @ZenGetter("siblings")
    public ZenText[] siblings() {
        var siblings = component.getSiblings();
        var result = new ZenText[siblings.size()];
        int i = 0;
        for (var sibling : siblings) result[i++] = new ZenText(sibling);
        return result;
    }

    @ZenMethod
    public ZenText append(ZenText text) {
        var next = value();
        next.appendSibling(text.value());
        return new ZenText(next);
    }

    @ZenMethod
    public ZenText color(String color) {
        var next = value();
        next.getStyle().setColor(TextFormatting.valueOf(color.toUpperCase(Locale.ROOT)));
        return new ZenText(next);
    }

    @ZenMethod
    public ZenText bold(boolean value) {
        return styled(style -> style.setBold(value));
    }

    @ZenMethod
    public ZenText italic(boolean value) {
        return styled(style -> style.setItalic(value));
    }

    @ZenMethod
    public ZenText underlined(boolean value) {
        return styled(style -> style.setUnderlined(value));
    }

    @ZenMethod
    public ZenText strikethrough(boolean value) {
        return styled(style -> style.setStrikethrough(value));
    }

    @ZenMethod
    public ZenText obfuscated(boolean value) {
        return styled(style -> style.setObfuscated(value));
    }

    @ZenMethod
    public ZenText insertion(String value) {
        return styled(style -> style.setInsertion(value));
    }

    @ZenMethod
    public ZenText click(String action, String value) {
        return styled(style -> style.setClickEvent(new ClickEvent(ClickEvent.Action.valueOf(action.toUpperCase(Locale.ROOT)), value)));
    }

    @ZenMethod
    public ZenText hover(String action, ZenText value) {
        return styled(style -> style.setHoverEvent(new HoverEvent(HoverEvent.Action.valueOf(action.toUpperCase(Locale.ROOT)), value.value())));
    }

    @ZenMethod
    public ZenText withoutStyle() {
        var next = value();
        next.setStyle(new Style());
        return new ZenText(next);
    }

    private ZenText styled(Consumer<Style> operation) {
        var next = value();
        operation.accept(next.getStyle());
        return new ZenText(next);
    }
}
