package com.circulation.prototype_eng.integration.crafttweaker.sync;

import com.circulation.prototype_eng.api.sync.PacketContext;
import com.circulation.prototype_eng.api.sync.PacketDirection;
import com.circulation.prototype_eng.integration.crafttweaker.text.ZenText;
import crafttweaker.annotations.ZenRegister;
import crafttweaker.api.minecraft.CraftTweakerMC;
import crafttweaker.api.player.IPlayer;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenGetter;
import stanhebben.zenscript.annotations.ZenMethod;

@ZenRegister
@ZenClass("mods.prototype_eng.sync.PacketContext")
@SuppressWarnings("unused")
public record ZenPacketContext(PacketContext value) {
    @ZenGetter("player")
    public IPlayer player() {
        return CraftTweakerMC.getIPlayer(value.player());
    }

    @ZenGetter("clientbound")
    public boolean clientbound() {
        return value.direction() == PacketDirection.CLIENTBOUND;
    }

    @ZenMethod
    public void reply(ZenPacketType type, ZenPacketWriter writer) {
        value.reply(type.value(), type.encode(writer));
    }

    @ZenMethod
    public void sendMessage(ZenText text) {
        value.player().sendMessage(text.value());
    }
}
