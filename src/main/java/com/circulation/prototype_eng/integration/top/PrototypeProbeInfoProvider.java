package com.circulation.prototype_eng.integration.top;

import ae2.api.integrations.igtooltip.ClientRegistration;
import ae2.api.integrations.igtooltip.CommonRegistration;
import ae2.api.integrations.igtooltip.TooltipBuilder;
import ae2.api.integrations.igtooltip.TooltipContext;
import ae2.api.integrations.igtooltip.TooltipProvider;
import com.circulation.prototype_eng.PrototypeEngineering;
import com.circulation.prototype_eng.Tags;
import com.circulation.prototype_eng.api.gui.EnergyHatchGuiHost;
import com.circulation.prototype_eng.api.gui.ParallelControllerGuiHost;
import com.circulation.prototype_eng.api.gui.ResourceHatchGuiHost;
import com.circulation.prototype_eng.api.integration.top.ProbeInfoRegistry;
import com.circulation.prototype_eng.api.machine.MachineControllerHost;
import com.circulation.prototype_eng.localization.ProbeText;
import com.circulation.prototype_eng.storage.MEPatternAssemblyBlockEntity;
import com.circulation.prototype_eng.storage.MEResourceHatchBlockEntity;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.WorldServer;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

public final class PrototypeProbeInfoProvider implements TooltipProvider {
    static final PrototypeProbeInfoProvider INSTANCE = new PrototypeProbeInfoProvider();
    static final String DATA_KEY = Tags.MOD_ID + ":probe";
    private static final ResourceLocation ID = new ResourceLocation(Tags.MOD_ID, "machine_information");
    private static final Object2ObjectOpenHashMap<UUID, Request> REQUESTS = new Object2ObjectOpenHashMap<>();

    private static boolean supported(TileEntity target) {
        return target instanceof MachineControllerHost || target instanceof ParallelControllerGuiHost
            || target instanceof EnergyHatchGuiHost || target instanceof ResourceHatchGuiHost
            || target instanceof MEResourceHatchBlockEntity || target instanceof MEPatternAssemblyBlockEntity
            || ProbeInfoRegistry.INSTANCE.hasProviders(target);
    }

    private static NBTTagCompound capture(TileEntity tile, EntityPlayer player) {
        var result = new NBTTagCompound();
        var custom = ProbeInfoRegistry.INSTANCE.capture(tile, player);
        if (!ProbeInfoRegistry.INSTANCE.replacesDefaults(custom))
            result.setTag("defaults", DefaultProbeInfo.capture(tile, player));
        result.setTag("custom", custom);
        result.setBoolean("ready", true);
        return result;
    }

    @Override
    public void registerCommon(CommonRegistration registration) {
        registration.addBlockEntityData(ID, TileEntity.class, this::provideServerData);
    }

    @Override
    public void registerClient(ClientRegistration registration) {
        registration.addBlockEntityBody(TileEntity.class, Block.class, ID, this::buildTooltip);
    }

    void provideServerData(EntityPlayer player, TileEntity tile, NBTTagCompound serverData) {
        var world = tile.getWorld();
        if (world == null || world.isRemote || player.world != world) return;
        if (!(world instanceof WorldServer server) || !server.isCallingFromMinecraftThread())
            throw new IllegalStateException("Probe information requires the server owner thread");
        if (tile.isInvalid() || !world.isBlockLoaded(tile.getPos()) || world.getTileEntity(tile.getPos()) != tile)
            return;
        var id = player.getUniqueID();
        if (!supported(tile)) {
            REQUESTS.remove(id);
            return;
        }
        if (!(tile instanceof MachineControllerHost host)) {
            REQUESTS.remove(id);
            try {
                serverData.setTag(DATA_KEY, capture(tile, player));
            } catch (RuntimeException | Error failure) {
                PrototypeEngineering.LOGGER.error("Cannot capture probe information at {}", tile.getPos(), failure);
                throw failure;
            }
            return;
        }
        var request = REQUESTS.get(id);
        if (request == null || request.tile != tile || request.sneaking != player.isSneaking()) {
            request = new Request(tile, player.isSneaking());
            REQUESTS.put(id, request);
        }
        if (!request.queued) {
            var pending = request;
            pending.queued = true;
            try {
                host.readDisplayAtBoundary(() -> {
                    try {
                        if (REQUESTS.get(id) != pending || !player.isEntityAlive() || player.world != world || tile.isInvalid()
                            || player.isSneaking() != pending.sneaking || !world.isBlockLoaded(tile.getPos())
                            || world.getTileEntity(tile.getPos()) != tile) return;
                        pending.captured = capture(tile, player);
                    } catch (RuntimeException | Error failure) {
                        pending.captured = null;
                        PrototypeEngineering.LOGGER.error("Cannot capture probe machine information at {}", tile.getPos(), failure);
                        throw failure;
                    } finally {
                        pending.queued = false;
                    }
                });
            } catch (RuntimeException | Error failure) {
                REQUESTS.remove(id, pending);
                PrototypeEngineering.LOGGER.error("Cannot request probe machine information at {}", tile.getPos(), failure);
                throw failure;
            }
        }
        serverData.setTag(DATA_KEY, request.captured == null ? new NBTTagCompound() : request.captured.copy());
    }

    private void buildTooltip(TileEntity target, TooltipContext context, TooltipBuilder tooltip) {
        if (!context.serverData().hasKey(DATA_KEY, 10)) return;
        var captured = context.serverData().getCompoundTag(DATA_KEY);
        if (!captured.getBoolean("ready")) {
            tooltip.addLine(ProbeText.Updating);
            return;
        }
        try {
            if (captured.hasKey("defaults", 10))
                DefaultProbeInfo.buildTooltip(captured.getCompoundTag("defaults"), tooltip);
            var customContext = new TooltipContext(captured.getCompoundTag("custom"), context.hitLocation(), context.player());
            ProbeInfoRegistry.INSTANCE.buildTooltip(target, customContext, tooltip);
        } catch (RuntimeException | Error failure) {
            PrototypeEngineering.LOGGER.error("Cannot display probe information at {}", target.getPos(), failure);
            throw failure;
        }
    }

    @SubscribeEvent
    public void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!event.player.world.isRemote) REQUESTS.remove(event.player.getUniqueID());
    }

    @SubscribeEvent
    public void unload(WorldEvent.Unload event) {
        if (!event.getWorld().isRemote)
            REQUESTS.values().removeIf(request -> request.tile.getWorld() == event.getWorld());
    }

    private static final class Request {
        private final TileEntity tile;
        private final boolean sneaking;
        private boolean queued;
        private @Nullable NBTTagCompound captured;

        private Request(TileEntity tile, boolean sneaking) {
            this.tile = tile;
            this.sneaking = sneaking;
        }
    }
}
