package com.circulation.prototype_eng.integration.crafttweaker.text;

import crafttweaker.api.data.IData;
import crafttweaker.annotations.ZenRegister;
import stanhebben.zenscript.annotations.ZenClass;

@FunctionalInterface
@ZenRegister
@ZenClass("mods.prototype_eng.text.JsonReader")
public interface ZenTextJsonReader {
    IData read(String json);
}
