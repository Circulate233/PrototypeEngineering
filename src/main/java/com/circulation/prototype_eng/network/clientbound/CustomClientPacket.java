package com.circulation.prototype_eng.network.clientbound;

import com.circulation.prototype_eng.PrototypeEngineering;
import com.circulation.prototype_eng.api.sync.PacketContext;
import com.circulation.prototype_eng.api.sync.PacketDirection;
import com.circulation.prototype_eng.api.sync.PacketRegistry;
import com.circulation.prototype_eng.network.ConnectionClientboundPacket;
import com.circulation.prototype_eng.network.CustomPacketPayload;
import io.netty.buffer.ByteBuf;

public final class CustomClientPacket extends ConnectionClientboundPacket {
    private CustomPacketPayload payload;

    public CustomClientPacket() {
    }

    public CustomClientPacket(CustomPacketPayload payload) {
        this.payload = payload;
    }

    @Override
    protected void read(ByteBuf buffer) {
        payload = CustomPacketPayload.read(buffer, PacketDirection.CLIENTBOUND);
    }

    @Override
    protected void write(ByteBuf buffer) {
        payload.write(buffer);
    }

    @Override
    protected void handleClientConnection(Object connection) {
        PacketRegistry.INSTANCE.require(payload.id(), PacketDirection.CLIENTBOUND)
                               .receive(payload.bytes(), new PacketContext(PacketDirection.CLIENTBOUND, PrototypeEngineering.proxy.customPacketPlayer()));
    }
}
