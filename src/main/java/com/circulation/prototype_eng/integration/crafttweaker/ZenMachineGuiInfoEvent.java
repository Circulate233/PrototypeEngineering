package com.circulation.prototype_eng.integration.crafttweaker;

import com.circulation.prototype_eng.api.machine.event.MachineGuiInfoEvent;
import com.circulation.prototype_eng.integration.crafttweaker.text.ZenText;
import crafttweaker.annotations.ZenRegister;
import crafttweaker.api.minecraft.CraftTweakerMC;
import crafttweaker.api.player.IPlayer;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenGetter;
import stanhebben.zenscript.annotations.ZenMethod;

@ZenRegister
@ZenClass("mods.prototype_eng.MachineGuiInfoEvent")
@SuppressWarnings("unused")
public record ZenMachineGuiInfoEvent(MachineGuiInfoEvent value) {
    @ZenGetter("controller")
    public ZenControllerContext controller() {
        return new ZenControllerContext(value.machine());
    }

    @ZenGetter("viewer")
    public IPlayer viewer() {
        return CraftTweakerMC.getIPlayer(value.viewer());
    }

    @ZenMethod
    public void addLine(String line) {
        value.addLine(line);
    }

    @ZenMethod
    public void addLine(ZenText line) {
        value.addLine(line.value());
    }
}
