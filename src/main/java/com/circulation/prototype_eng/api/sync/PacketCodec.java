package com.circulation.prototype_eng.api.sync;

import net.minecraft.network.PacketBuffer;

import java.io.IOException;

public interface PacketCodec<T> {
    void encode(PacketBuffer buffer, T value) throws IOException;

    T decode(PacketBuffer buffer) throws IOException;
}
