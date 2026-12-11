package com.circulation.prototype_eng.integration.top;

import ae2.api.integrations.theoneprobe.TopBlockContext;
import ae2.api.integrations.theoneprobe.TopEntityContext;
import com.circulation.prototype_eng.api.gui.EnergyHatchGuiHost;
import mcjty.theoneprobe.api.IProbeConfig;
import mcjty.theoneprobe.api.IProbeConfigProvider;
import mcjty.theoneprobe.api.IProbeHitData;
import mcjty.theoneprobe.api.IProbeHitEntityData;
import mcjty.theoneprobe.api.ITheOneProbe;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;

public final class TopRegistration implements ae2.api.integrations.theoneprobe.TopIntegration, IProbeConfigProvider {
    @Override
    public void register(ITheOneProbe top) {
        top.registerProbeConfigProvider(this);
        TopTextComponent.elementId = top.registerElementFactory(TopTextComponent::read);
        TopIntegration.nativeText = (tooltip, text) -> {
            var info = tooltip.extension(TopBlockContext.class).map(TopBlockContext::info)
                              .or(() -> tooltip.extension(TopEntityContext.class).map(TopEntityContext::info));
            if (info.isEmpty()) return false;
            info.get().element(new TopTextComponent(text));
            return true;
        };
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
