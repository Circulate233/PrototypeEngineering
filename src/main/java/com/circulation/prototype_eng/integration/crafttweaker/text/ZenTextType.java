package com.circulation.prototype_eng.integration.crafttweaker.text;

import ae2.text.TextComponents;
import com.circulation.prototype_eng.PrototypeEngineering;
import com.circulation.prototype_eng.integration.crafttweaker.sync.ZenPacketBuffer;
import com.google.gson.JsonObject;
import crafttweaker.annotations.ZenRegister;
import crafttweaker.api.data.IData;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.text.ITextComponent;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenGetter;
import stanhebben.zenscript.annotations.ZenMethod;

import java.util.Objects;
import java.util.function.Supplier;

@ZenRegister
@ZenClass("mods.prototype_eng.text.TextType")
@SuppressWarnings("unused")
public final class ZenTextType {
    private final String id;
    private final ZenTextRenderer renderer;
    private final ZenTextJsonWriter jsonWriter;
    private final ZenTextJsonReader jsonReader;
    private final ZenTextPacketWriter packetWriter;
    private final ZenTextPacketReader packetReader;

    ZenTextType(String id, ZenTextRenderer renderer, ZenTextJsonWriter jsonWriter, ZenTextJsonReader jsonReader,
                ZenTextPacketWriter packetWriter, ZenTextPacketReader packetReader) {
        this.id = id;
        this.renderer = Objects.requireNonNull(renderer);
        this.jsonWriter = Objects.requireNonNull(jsonWriter);
        this.jsonReader = Objects.requireNonNull(jsonReader);
        this.packetWriter = Objects.requireNonNull(packetWriter);
        this.packetReader = Objects.requireNonNull(packetReader);
    }

    @ZenGetter("id")
    public String id() {
        return id;
    }

    @ZenMethod
    public ZenText create(IData data) {
        return new ZenText(new ScriptTextComponent(this, data));
    }

    ITextComponent render(IData data) {
        return invoke("render", () -> Objects.requireNonNull(renderer.render(data), "Rendered text").value());
    }

    JsonObject encodeJson(IData data) {
        return invoke("write JSON", () -> ZenCustomTexts.object(jsonWriter.write(data)));
    }

    ScriptTextComponent decodeJson(JsonObject data) {
        return invoke("read JSON", () -> new ScriptTextComponent(this, jsonReader.read(data.toString())));
    }

    void encodePacket(PacketBuffer target, IData data) {
        invoke("write packet", () -> {
            try (var buffer = ZenPacketBuffer.borrowWriting(target)) {
                packetWriter.write(buffer, data);
            }
            return null;
        });
    }

    ScriptTextComponent decodePacket(PacketBuffer source) {
        return invoke("read packet", () -> {
            IData data;
            try (var buffer = ZenPacketBuffer.borrowReading(source)) {
                data = packetReader.read(buffer);
            }
            var text = new ScriptTextComponent(this, data);
            var decorations = Objects.requireNonNull(TextComponents.readFromPacket(source), "Text decorations");
            text.setStyle(decorations.getStyle().createDeepCopy());
            for (var sibling : decorations.getSiblings()) text.appendSibling(sibling.createCopy());
            return text;
        });
    }

    private <T> T invoke(String operation, Supplier<T> action) {
        try {
            return action.get();
        } catch (RuntimeException | Error failure) {
            PrototypeEngineering.LOGGER.error("Custom text {} failed to {}", id, operation, failure);
            throw failure;
        }
    }
}
