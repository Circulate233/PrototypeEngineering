package com.circulation.prototype_eng.integration.crafttweaker.sync;

import com.circulation.prototype_eng.api.sync.PacketType;
import crafttweaker.annotations.ZenRegister;
import crafttweaker.api.entity.IEntity;
import crafttweaker.api.minecraft.CraftTweakerMC;
import crafttweaker.api.player.IPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenGetter;
import stanhebben.zenscript.annotations.ZenMethod;

@ZenRegister
@ZenClass("mods.prototype_eng.sync.PacketType")
@SuppressWarnings("unused")
public record ZenPacketType(PacketType<byte[]> value) {
    public byte[] encode(ZenPacketWriter writer) {
        try (var buffer = ZenPacketBuffer.writing()) {
            writer.write(buffer);
            return buffer.bytes();
        }
    }

    @ZenGetter("id")
    public String id() {
        return value.id().toString();
    }

    @ZenMethod
    public void sendToServer(ZenPacketWriter writer) {
        value.sendToServer(encode(writer));
    }

    @ZenMethod
    public void sendTo(IPlayer player, ZenPacketWriter writer) {
        var nativePlayer = CraftTweakerMC.getPlayer(player);
        if (!(nativePlayer instanceof EntityPlayerMP server))
            throw new IllegalArgumentException("Server-side player required");
        value.sendTo(server, encode(writer));
    }

    @ZenMethod
    public void sendToAll(ZenPacketWriter writer) {
        value.sendToAll(encode(writer));
    }

    @ZenMethod
    public void sendToDimension(int dimension, ZenPacketWriter writer) {
        value.sendToDimension(dimension, encode(writer));
    }

    @ZenMethod
    public void sendToAllAround(int dimension, double x, double y, double z, double radius, ZenPacketWriter writer) {
        value.sendToAllAround(new NetworkRegistry.TargetPoint(dimension, x, y, z, radius), encode(writer));
    }

    @ZenMethod
    public void sendToTracking(IEntity entity, ZenPacketWriter writer) {
        value.sendToTracking(CraftTweakerMC.getEntity(entity), encode(writer));
    }
}
