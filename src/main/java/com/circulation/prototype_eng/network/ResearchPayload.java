package com.circulation.prototype_eng.network;

import net.minecraft.network.PacketBuffer;

import java.nio.charset.StandardCharsets;

/**
 * UTF-8 text fields shared by research packet codecs.
 */
public final class ResearchPayload {

    private ResearchPayload() {
    }

    public static String readText(PacketBuffer data) {
        int size = data.readVarInt();
        if (size < 0 || size > data.readableBytes()) throw new IllegalArgumentException("Invalid research text length");
        return data.readCharSequence(size, StandardCharsets.UTF_8).toString();
    }

    public static void writeText(PacketBuffer data, String text) {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        data.writeVarInt(bytes.length);
        data.writeBytes(bytes);
    }

}
