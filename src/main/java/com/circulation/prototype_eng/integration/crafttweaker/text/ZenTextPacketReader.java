package com.circulation.prototype_eng.integration.crafttweaker.text;

import crafttweaker.api.data.IData;
import com.circulation.prototype_eng.integration.crafttweaker.sync.ZenPacketBuffer;
import crafttweaker.annotations.ZenRegister;
import stanhebben.zenscript.annotations.ZenClass;

@FunctionalInterface
@ZenRegister
@ZenClass("mods.prototype_eng.text.PacketReader")
public interface ZenTextPacketReader {
    IData read(ZenPacketBuffer buffer);
}
