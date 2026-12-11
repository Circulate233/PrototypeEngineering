package com.circulation.prototype_eng.integration.crafttweaker.top;

import ae2.api.integrations.igtooltip.TooltipBuilder;
import ae2.api.integrations.igtooltip.TooltipContext;
import com.circulation.prototype_eng.api.integration.top.ProbeInfoRegistry;
import com.circulation.prototype_eng.api.registration.DefinitionRegistrations;
import crafttweaker.annotations.ZenRegister;
import crafttweaker.mc1120.data.NBTConverter;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

import java.util.Locale;
import java.util.Objects;

@ZenRegister
@ZenClass("mods.prototype_eng.top.ProbeInformation")
@SuppressWarnings("unused")
public final class ZenProbeInformation {
    private ZenProbeInformation() {
    }

    @ZenMethod
    public static void machine(String id, String mode, ZenProbeCollector collector, ZenProbeBody body) {
        var key = new ResourceLocation(id);
        var display = mode(mode, collector, body);
        DefinitionRegistrations.probes(event -> event.registry().registerMachine(key, display,
            (player, host, data) -> data.merge(collect(collector, new ZenProbeCapture(host.blockEntity(), player))),
            (_, context, builder) -> build(body, context, builder)));
    }

    @ZenMethod
    public static void blockEntity(String className, String mode, ZenProbeCollector collector, ZenProbeBody body) {
        var display = mode(mode, collector, body);
        final Class<? extends TileEntity> type;
        try {
            type = Class.forName(className, false, ZenProbeInformation.class.getClassLoader()).asSubclass(TileEntity.class);
        } catch (ClassNotFoundException failure) {
            throw new IllegalArgumentException("Unknown probe block entity class: " + className, failure);
        }
        DefinitionRegistrations.probes(event -> event.registry().registerBlockEntity(type, display,
            (player, target, data) -> data.merge(collect(collector, new ZenProbeCapture(target, player))),
            (_, context, builder) -> build(body, context, builder)));
    }

    private static ProbeInfoRegistry.Mode mode(String mode, ZenProbeCollector collector, ZenProbeBody body) {
        Objects.requireNonNull(collector, "Probe collector");
        Objects.requireNonNull(body, "Probe body");
        return ProbeInfoRegistry.Mode.valueOf(mode.toUpperCase(Locale.ROOT));
    }

    private static NBTTagCompound collect(ZenProbeCollector collector, ZenProbeCapture context) {
        var tag = NBTConverter.from(Objects.requireNonNull(collector.collect(context), "Probe collector data"));
        if (!(tag instanceof NBTTagCompound compound))
            throw new IllegalArgumentException("Probe collector must return an IData map");
        return compound.copy();
    }

    private static void build(ZenProbeBody body, TooltipContext context,
                              TooltipBuilder builder) {
        var view = new ZenProbeBuilder(builder);
        try {
            body.build(new ZenProbeContext(context), view);
        } finally {
            view.close();
        }
    }
}
