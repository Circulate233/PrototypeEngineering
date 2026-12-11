package com.circulation.prototype_eng.integration.crafttweaker.text;

import ae2.text.CustomTextComponents;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import crafttweaker.annotations.ZenRegister;
import crafttweaker.api.data.IData;
import crafttweaker.mc1120.data.NBTConverter;
import net.minecraft.nbt.JsonToNBT;
import net.minecraft.nbt.NBTException;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

@ZenRegister
@ZenClass("mods.prototype_eng.text.CustomTexts")
@SuppressWarnings("unused")
public final class ZenCustomTexts {
    private static final Gson JSON = new Gson();
    private static final Map<String, ZenTextType> TYPES = new LinkedHashMap<>();

    private ZenCustomTexts() {
    }

    @ZenMethod
    public static ZenTextType register(String id, ZenTextRenderer renderer) {
        return register(id, renderer, data -> {
            var json = new JsonObject();
            json.addProperty("state", compound(data).toString());
            return json.toString();
        }, json -> {
            try {
                return NBTConverter.from(JsonToNBT.getTagFromJson(object(json).get("state").getAsString()), true);
            } catch (NBTException failure) {
                throw new IllegalArgumentException("Invalid custom text state: " + id, failure);
            }
        }, (buffer, data) -> buffer.writeNbt(data), buffer -> Objects.requireNonNull(buffer.readNbt(), "Text state"));
    }

    @ZenMethod
    public static synchronized ZenTextType register(String id, ZenTextRenderer renderer,
                                                    ZenTextJsonWriter jsonWriter, ZenTextJsonReader jsonReader,
                                                    ZenTextPacketWriter packetWriter, ZenTextPacketReader packetReader) {
        var key = new ResourceLocation(id).toString();
        var type = new ZenTextType(key, renderer, jsonWriter, jsonReader, packetWriter, packetReader);
        CustomTextComponents.register(key, type::decodeJson, type::decodePacket);
        TYPES.put(key, type);
        return type;
    }

    @ZenMethod
    public static synchronized ZenTextType get(String id) {
        return Objects.requireNonNull(TYPES.get(new ResourceLocation(id).toString()), "Unknown script text type: " + id);
    }

    @ZenMethod
    public static ZenText decodeJson(String id, String json) {
        return new ZenText(CustomTextComponents.decodeJson(id, object(json)));
    }

    static JsonObject object(String json) {
        var value = JSON.fromJson(Objects.requireNonNull(json, "Text JSON"), JsonElement.class);
        if (value == null || !value.isJsonObject())
            throw new IllegalArgumentException("Custom text data must be a JSON object");
        return value.getAsJsonObject();
    }

    private static NBTTagCompound compound(IData data) {
        var tag = NBTConverter.from(data);
        if (!(tag instanceof NBTTagCompound compound))
            throw new IllegalArgumentException("Default custom text codec requires compound IData");
        return compound;
    }
}
