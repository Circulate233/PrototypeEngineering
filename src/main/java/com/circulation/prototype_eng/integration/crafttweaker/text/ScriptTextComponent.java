package com.circulation.prototype_eng.integration.crafttweaker.text;

import ae2.text.ICustomTextComponent;
import ae2.text.TextComponents;
import com.google.gson.JsonObject;
import crafttweaker.api.data.IData;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.Style;
import net.minecraft.util.text.TextComponentString;
import org.jetbrains.annotations.NotNull;

import java.util.Iterator;
import java.util.List;
import java.util.Objects;

final class ScriptTextComponent implements ICustomTextComponent {
    private final ZenTextType type;
    private final IData data;
    private final ITextComponent decorations = new TextComponentString("");

    ScriptTextComponent(ZenTextType type, IData data) {
        this.type = type;
        this.data = Objects.requireNonNull(data, "Custom text data").immutable();
    }

    IData data() {
        return data;
    }

    @Override
    public String getTypeId() {
        return type.id();
    }

    @Override
    public JsonObject writeJson() {
        return type.encodeJson(data);
    }

    @Override
    public void writeToPacket(PacketBuffer buffer) {
        type.encodePacket(buffer, data);
        TextComponents.writeToPacket(buffer, decorations);
    }

    @Override
    public ITextComponent setStyle(Style style) {
        decorations.setStyle(Objects.requireNonNull(style));
        return this;
    }

    @Override
    public Style getStyle() {
        return decorations.getStyle();
    }

    @Override
    public ITextComponent appendText(String text) {
        return appendSibling(new TextComponentString(text));
    }

    @Override
    public ITextComponent appendSibling(ITextComponent component) {
        decorations.appendSibling(component);
        return this;
    }

    @Override
    public String getUnformattedComponentText() {
        return type.render(data).getUnformattedComponentText();
    }

    @Override
    public String getUnformattedText() {
        return resolve().getUnformattedText();
    }

    @Override
    public String getFormattedText() {
        return resolve().getFormattedText();
    }

    @Override
    public List<ITextComponent> getSiblings() {
        return decorations.getSiblings();
    }

    @Override
    public ITextComponent createCopy() {
        var copy = new ScriptTextComponent(type, data);
        copy.setStyle(getStyle().createDeepCopy());
        for (var sibling : getSiblings()) copy.appendSibling(sibling.createCopy());
        return copy;
    }

    @Override
    public @NotNull Iterator<ITextComponent> iterator() {
        return resolve().iterator();
    }

    private ITextComponent resolve() {
        var rendered = type.render(data);
        rendered.getStyle().setParentStyle(getStyle());
        for (var sibling : getSiblings()) rendered.appendSibling(sibling.createCopy());
        return rendered;
    }
}
