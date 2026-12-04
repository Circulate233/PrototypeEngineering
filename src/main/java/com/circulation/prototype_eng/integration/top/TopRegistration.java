package com.circulation.prototype_eng.integration.top;

import mcjty.theoneprobe.api.ITheOneProbe;
import mcjty.theoneprobe.api.IProbeConfig;
import mcjty.theoneprobe.api.IProbeConfigProvider;
import mcjty.theoneprobe.api.IProbeHitData;
import mcjty.theoneprobe.api.IProbeHitEntityData;
import com.circulation.prototype_eng.api.gui.EnergyHatchGuiHost;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.world.World;

import java.util.function.Function;

public final class TopRegistration implements Function<ITheOneProbe, Void>, IProbeConfigProvider {
    @Override
    public Void apply(ITheOneProbe top) {
        top.registerProbeConfigProvider(this);
        return null;
    }

    @Override
    public void getProbeConfig(IProbeConfig config, EntityPlayer player, World world, Entity entity, IProbeHitEntityData hit) {
    }

    @Override
    public void getProbeConfig(IProbeConfig config, EntityPlayer player, World world, IBlockState state, IProbeHitData hit) {
        if (world.isBlockLoaded(hit.getPos()) && world.getTileEntity(hit.getPos()) instanceof EnergyHatchGuiHost)
            config.setRFMode(0);
    }
}
