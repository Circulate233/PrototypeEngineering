package com.circulation.prototype_eng.integration.crafttweaker.text;

import crafttweaker.api.data.IData;
import crafttweaker.annotations.ZenRegister;
import stanhebben.zenscript.annotations.ZenClass;

@FunctionalInterface
@ZenRegister
@ZenClass("mods.prototype_eng.text.Renderer")
public interface ZenTextRenderer {
    ZenText render(IData data);
}
