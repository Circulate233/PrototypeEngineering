package com.circulation.prototype_eng.integration.crafttweaker.text;

import crafttweaker.annotations.ZenRegister;
import crafttweaker.api.data.IData;
import stanhebben.zenscript.annotations.ZenClass;

@FunctionalInterface
@ZenRegister
@ZenClass("mods.prototype_eng.text.Renderer")
public interface ZenTextRenderer {
    ZenText render(IData data);
}
