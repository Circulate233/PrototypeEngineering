package com.circulation.prototype_eng.network;

import com.circulation.prototype_eng.api.sync.PacketContext;
import com.circulation.prototype_eng.api.sync.PacketDirection;
import com.circulation.prototype_eng.api.sync.PacketRegistry;
import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import org.jetbrains.annotations.Nullable;

public final class CustomServerPacket implements IMessage {
    private CustomPacketPayload payload;

    public CustomServerPacket() {
    }

    public CustomServerPacket(CustomPacketPayload payload) {
        this.payload = payload;
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        payload = CustomPacketPayload.read(buffer, PacketDirection.SERVERBOUND);
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        payload.write(buffer);
    }

    public static final class Handler implements IMessageHandler<CustomServerPacket, IMessage> {
        @Override
        public @Nullable IMessage onMessage(CustomServerPacket message, MessageContext context) {
            var connection = context.getServerHandler();
            var player = connection.player;
            player.getServerWorld().addScheduledTask(() -> {
                if (player.connection != connection || !connection.netManager.isChannelOpen()) return;
                PacketRegistry.INSTANCE.require(message.payload.id(), PacketDirection.SERVERBOUND)
                                       .receive(message.payload.bytes(), new PacketContext(PacketDirection.SERVERBOUND, player));
            });
            return null;
        }
    }
}
