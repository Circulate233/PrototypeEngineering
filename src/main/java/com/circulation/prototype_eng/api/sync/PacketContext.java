package com.circulation.prototype_eng.api.sync;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;

import java.util.Objects;

public record PacketContext(PacketDirection direction, EntityPlayer player) {
    public PacketContext {
        Objects.requireNonNull(direction);
        Objects.requireNonNull(player);
    }

    public EntityPlayerMP serverPlayer() {
        if (!(player instanceof EntityPlayerMP server))
            throw new IllegalStateException("Packet is not being handled on the server");
        return server;
    }

    public <T> void reply(PacketType<T> type, T value) {
        if (direction == PacketDirection.SERVERBOUND) type.sendTo(serverPlayer(), value);
        else type.sendToServer(value);
    }
}
