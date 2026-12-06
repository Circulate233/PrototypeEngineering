package com.circulation.prototype_eng.integration.crafttweaker.sync;

import crafttweaker.annotations.ZenRegister;
import stanhebben.zenscript.annotations.ZenClass;

@ZenRegister
@ZenClass("mods.prototype_eng.sync.PacketWriter")
@FunctionalInterface
public interface ZenPacketWriter {
    void write(ZenPacketBuffer buffer);
}
