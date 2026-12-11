package com.circulation.prototype_eng.integration.crafttweaker.top;

import com.circulation.prototype_eng.api.machine.MachineControllerHost;
import com.circulation.prototype_eng.integration.crafttweaker.ZenControllerContext;
import crafttweaker.annotations.ZenRegister;
import crafttweaker.api.minecraft.CraftTweakerMC;
import crafttweaker.api.player.IPlayer;
import crafttweaker.api.world.IWorld;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenGetter;

import java.util.Objects;

@ZenRegister
@ZenClass("mods.prototype_eng.top.Capture")
@SuppressWarnings("unused")
public record ZenProbeCapture(TileEntity target, EntityPlayer actor) {
    @ZenGetter("x")
    public int x() {
        return target.getPos().getX();
    }

    @ZenGetter("y")
    public int y() {
        return target.getPos().getY();
    }

    @ZenGetter("z")
    public int z() {
        return target.getPos().getZ();
    }

    @ZenGetter("player")
    public IPlayer player() {
        return CraftTweakerMC.getIPlayer(actor);
    }

    @ZenGetter("world")
    public IWorld world() {
        return CraftTweakerMC.getIWorld(target.getWorld());
    }

    @ZenGetter("machine")
    public boolean machine() {
        return target instanceof MachineControllerHost;
    }

    @ZenGetter("controller")
    public ZenControllerContext controller() {
        if (!(target instanceof MachineControllerHost host))
            throw new IllegalStateException("Probe target is not a machine controller");
        return new ZenControllerContext(Objects.requireNonNull(host.machine(), "Probe machine is not attached"));
    }
}
