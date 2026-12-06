package com.circulation.prototype_eng.integration.crafttweaker.sync;

import crafttweaker.annotations.ZenRegister;
import stanhebben.zenscript.annotations.ZenClass;

@ZenRegister
@ZenClass("mods.prototype_eng.sync.PacketHandler")
@FunctionalInterface
public interface ZenPacketHandler {
    void handle(ZenPacketBuffer buffer, ZenPacketContext context);
}
