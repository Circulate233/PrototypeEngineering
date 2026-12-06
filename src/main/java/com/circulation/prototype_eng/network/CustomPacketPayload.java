package com.circulation.prototype_eng.network;

import com.circulation.prototype_eng.api.sync.PacketDirection;
import com.circulation.prototype_eng.api.sync.PacketRegistry;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.ResourceLocation;
import io.netty.buffer.ByteBuf;

public record CustomPacketPayload(ResourceLocation id, byte[] bytes) {
    public static CustomPacketPayload read(ByteBuf data, PacketDirection direction) {
        var packet = new PacketBuffer(data);
        var id = packet.readResourceLocation();
        PacketRegistry.INSTANCE.require(id, direction);
        var bytes = new byte[packet.readableBytes()];
        packet.readBytes(bytes);
        return new CustomPacketPayload(id, bytes);
    }

    public void write(ByteBuf data) {
        var packet = new PacketBuffer(data);
        packet.writeResourceLocation(id);
        packet.writeBytes(bytes);
    }
}
