package com.circulation.prototype_eng.integration.top;

import net.minecraftforge.common.util.Constants;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.nbt.NBTTagCompound;
import mcjty.theoneprobe.api.ProbeMode;
import mcjty.theoneprobe.api.IProbeInfoProvider;
import mcjty.theoneprobe.api.IProbeInfo;
import java.util.Objects;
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

public final class TopRegistration implements Function<ITheOneProbe, Void>, IProbeConfigProvider, IProbeInfoProvider {
    @Override
    public Void apply(ITheOneProbe top) {
        top.registerProbeConfigProvider(this);
        TopTextComponent.elementId = top.registerElementFactory(TopTextComponent::read);
        top.registerProvider(this);
        return null;
    }

    @Override
    public String getID() {
        return "prototype_eng:native_messages";
    }

    @Override
    public void addProbeInfo(ProbeMode mode, IProbeInfo info,
                             EntityPlayer player, World world, IBlockState state, IProbeHitData hit) {
        if (!world.isBlockLoaded(hit.getPos())) return;
        var tile = world.getTileEntity(hit.getPos());
        if (tile == null) return;
        var captured = new NBTTagCompound();
        PrototypeProbeInfoProvider.INSTANCE.provideServerData(player, tile, captured);
        var data = captured.getCompoundTag(PrototypeProbeInfoProvider.DATA_KEY).getCompoundTag("defaults");
        var rows = data.getTagList("Rows", Constants.NBT.TAG_COMPOUND);
        for (int i = 0; i < rows.tagCount(); i++) {
            var row = rows.getCompoundTagAt(i);
            if (row.hasKey("Component", Constants.NBT.TAG_STRING)) {
                var label = new net.minecraft.util.text.TextComponentTranslation(row.getString("Source"));
                label.setStyle(new net.minecraft.util.text.Style().setColor(net.minecraft.util.text.TextFormatting.RED));
                label.appendText(": ");
                label.appendSibling(Objects.requireNonNull(ITextComponent.Serializer.jsonToComponent(row.getString("Component"))));
                info.element(new TopTextComponent(label));
            }
        }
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
