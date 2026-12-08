package com.circulation.prototype_eng.integration.crafttweaker.top;

import crafttweaker.annotations.ZenRegister;
import stanhebben.zenscript.annotations.*;
import ae2.api.integrations.igtooltip.TooltipContext;
import crafttweaker.api.data.IData;
import crafttweaker.api.player.IPlayer;
import crafttweaker.api.minecraft.CraftTweakerMC;
import crafttweaker.mc1120.data.NBTConverter;

@ZenRegister
@ZenClass("mods.prototype_eng.top.Context")
@SuppressWarnings("unused")
public record ZenProbeContext(TooltipContext value) {
    @ZenGetter("data")
    public IData data() {
        return NBTConverter.from(value.serverData().copy(), true);
    }

    @ZenGetter("player")
    public IPlayer player() {
        return CraftTweakerMC.getIPlayer(value.player());
    }

    @ZenGetter("hitX")
    public double hitX() {
        return value.hitLocation().x;
    }

    @ZenGetter("hitY")
    public double hitY() {
        return value.hitLocation().y;
    }

    @ZenGetter("hitZ")
    public double hitZ() {
        return value.hitLocation().z;
    }
}
