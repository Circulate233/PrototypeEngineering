package com.circulation.prototype_eng.network;

import com.circulation.prototype_eng.network.clientbound.ResearchViewPacket;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ClientboundDeliveryTest {
    @Test
    void decodedResearchReplyCannotBeRetaggedForAnotherConnection() {
        var packet = new ResearchViewPacket(ResearchViewPacket.LAYOUT, 3,
            new ResearchViewTransfer.Part(UUID.randomUUID(), 0, true, new byte[]{17}));
        var delivery = new Delivery();
        var bytes = Unpooled.buffer();
        try {
            packet.toBytes(bytes);
            delivery.fromBytes(bytes);
        } finally {
            bytes.release();
        }
        var original = new Object();
        delivery.receiveConnection(original);
        delivery.dispatchClient(new Object());
        assertEquals(0, delivery.received);
        delivery.dispatchClient(original);
        assertEquals(17, delivery.received);
    }

    private static final class Delivery extends ConnectionClientboundPacket {
        private final ResearchViewPacket packet = new ResearchViewPacket();
        private int received;

        @Override
        protected void read(ByteBuf buffer) {
            packet.fromBytes(buffer);
        }

        @Override
        protected void write(ByteBuf buffer) {
            packet.toBytes(buffer);
        }

        @Override
        protected void handleClientConnection(Object receivedConnection) {
            received = packet.part().bytes()[0];
        }
    }
}
