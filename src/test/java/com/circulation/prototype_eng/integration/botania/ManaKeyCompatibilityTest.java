package com.circulation.prototype_eng.integration.botania;

import ae2.api.config.Actionable;
import appbot.ae2.AEManaKey;
import appbot.ae2.AEManaKeyType;
import com.circulation.prototype_eng.api.storage.HatchMode;
import io.netty.buffer.Unpooled;
import net.minecraft.network.PacketBuffer;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class ManaKeyCompatibilityTest {
    @Test
    void keyUsesTheAppBotPayloadAndBothDecodersKeepTheNextPacketField() {
        var reference = AEManaKey.KEY;
        var local = ManaKey.INSTANCE;
        assertEquals(reference.getType().getId(), local.getType().getId());
        assertEquals(reference.getId(), local.getId());
        assertEquals(reference.toTag(), local.toTag());
        assertSame(local, local.getType().loadKeyFromTag(reference.toTag()));
        assertSame(reference, reference.getType().loadKeyFromTag(local.toTag()));

        var packet = new PacketBuffer(Unpooled.buffer());
        try {
            local.writeToPacket(packet);
            reference.writeToPacket(packet);
            int nextField = 254;
            packet.writeVarInt(nextField);
            assertSame(reference, AEManaKeyType.TYPE.readFromPacket(packet));
            assertSame(local, local.getType().readFromPacket(packet));
            assertEquals(nextField, packet.readVarInt());
        } finally {
            packet.release();
        }
    }

    @Test
    void nativeInputSimulatesThenFillsOneBalanceAndCannotWithdraw() {
        for (var key : List.of(ManaKey.INSTANCE, AEManaKey.KEY)) {
            var tile = new ManaHatchTile(2, HatchMode.INPUT, key);
            int capacity = tile.configuredCapacity();
            assertEquals(capacity, tile.insertMana(Integer.MAX_VALUE, Actionable.SIMULATE));
            assertEquals(0, tile.getCurrentMana());

            int received = capacity / 2;
            tile.recieveMana(received);
            assertEquals(capacity - received, tile.getAvailableSpaceForMana());
            assertEquals(capacity - received, tile.appbot$insert(Integer.MAX_VALUE, Actionable.MODULATE));
            tile.recieveMana(-received);
            assertEquals(0, tile.appbot$extract(received, Actionable.MODULATE));
            assertEquals(capacity, tile.getCurrentMana());
            assertEquals(0, tile.getAvailableSpaceForMana());
        }
    }
}
