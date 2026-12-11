package com.circulation.prototype_eng.integration.crafttweaker.sync;

import com.circulation.prototype_eng.api.sync.PacketCodec;
import com.circulation.prototype_eng.api.sync.PacketDirection;
import com.circulation.prototype_eng.api.sync.PacketRegistry;
import com.circulation.prototype_eng.api.sync.PacketType;
import crafttweaker.annotations.ZenRegister;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.ResourceLocation;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

@ZenRegister
@ZenClass("mods.prototype_eng.sync.Packets")
public final class ZenPackets {
    private ZenPackets() {
    }

    @ZenMethod
    public static ZenPacketType registerClientbound(String id, ZenPacketHandler handler) {
        return register(id, PacketDirection.CLIENTBOUND, handler);
    }

    @ZenMethod
    public static ZenPacketType registerServerbound(String id, ZenPacketHandler handler) {
        return register(id, PacketDirection.SERVERBOUND, handler);
    }

    @ZenMethod
    @SuppressWarnings("unchecked")
    public static ZenPacketType get(String id) {
        var type = PacketRegistry.INSTANCE.require(new ResourceLocation(id));
        if (type.payloadType() != byte[].class)
            throw new IllegalArgumentException("Packet does not use the script buffer codec: " + id);
        return new ZenPacketType((PacketType<byte[]>) type);
    }

    private static ZenPacketType register(String id, PacketDirection direction, ZenPacketHandler handler) {
        var type = PacketRegistry.INSTANCE.register(new ResourceLocation(id), byte[].class, direction, new PacketCodec<>() {
            @Override
            public void encode(PacketBuffer buffer, byte[] value) {
                buffer.writeBytes(value);
            }

            @Override
            public byte[] decode(PacketBuffer buffer) {
                var bytes = new byte[buffer.readableBytes()];
                buffer.readBytes(bytes);
                return bytes;
            }
        }, (bytes, context) -> {
            try (var buffer = ZenPacketBuffer.reading(bytes)) {
                handler.handle(buffer, new ZenPacketContext(context));
                if (buffer.remaining() != 0) throw new IllegalArgumentException("Unread script packet bytes: " + id);
            }
        });
        return new ZenPacketType(type);
    }
}
