package com.circulation.prototype_eng.api.integration.top;

import ae2.api.integrations.igtooltip.TooltipBuilder;
import ae2.api.integrations.igtooltip.TooltipContext;
import ae2.api.integrations.igtooltip.providers.BodyProvider;
import ae2.api.integrations.igtooltip.providers.ServerDataProvider;
import com.circulation.prototype_eng.api.machine.MachineControllerHost;
import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.util.Constants;

import java.util.Objects;

public final class ProbeInfoRegistry {
    public static final ProbeInfoRegistry INSTANCE = new ProbeInfoRegistry();
    private static final String REPLACE_DEFAULTS = "ReplaceDefaults";
    private static final String PROVIDERS = "Providers";
    private static final String MACHINE_TYPE = "MachineType";
    private final Object2ObjectLinkedOpenHashMap<ResourceLocation, Registration<MachineControllerHost>> machines = new Object2ObjectLinkedOpenHashMap<>();
    private final Object2ObjectLinkedOpenHashMap<Class<? extends TileEntity>, BlockEntityRegistration<?>> blockEntities = new Object2ObjectLinkedOpenHashMap<>();
    private volatile boolean frozen;

    public synchronized void registerMachine(ResourceLocation type, Mode mode, ServerDataProvider<? super MachineControllerHost> dataProvider,
                                             BodyProvider<? super MachineControllerHost> bodyProvider) {
        requireRegistration();
        Objects.requireNonNull(type, "Machine type");
        var registration = new Registration<MachineControllerHost>("machine:" + type, mode, dataProvider, bodyProvider);
        if (machines.putIfAbsent(type, registration) != null)
            throw new IllegalArgumentException("Duplicate tooltip machine display: " + type);
    }

    public synchronized <T extends TileEntity> void registerBlockEntity(Class<T> type, Mode mode, ServerDataProvider<? super T> dataProvider,
                                                                        BodyProvider<? super T> bodyProvider) {
        requireRegistration();
        Objects.requireNonNull(type, "Block entity type");
        var registration = new Registration<T>("tile:" + type.getName(), mode, dataProvider, bodyProvider);
        if (blockEntities.putIfAbsent(type, new BlockEntityRegistration<>(type, registration)) != null)
            throw new IllegalArgumentException("Duplicate tooltip block entity display: " + type.getName());
    }

    public synchronized void freeze() {
        requireRegistration();
        frozen = true;
    }

    private void requireRegistration() {
        if (frozen) throw new IllegalStateException("Tooltip display registration is closed");
    }

    private void requireFrozen() {
        if (!frozen) throw new IllegalStateException("Tooltip display registration is not closed");
    }

    public boolean hasProviders(TileEntity target) {
        requireFrozen();
        Objects.requireNonNull(target, "Block entity");
        for (var registration : blockEntities.values()) {
            if (registration.type().isInstance(target)) return true;
        }
        return !machines.isEmpty() && target instanceof MachineControllerHost host && machines.containsKey(host.type().id());
    }

    /**
     * Call on the target's server owner after machine workers have joined. Each provider receives its own NBT compound,
     * which it must finish writing before returning and must not retain for asynchronous updates.
     * Matching tile providers run in registration order, followed by the exact machine-type provider.
     */
    public NBTTagCompound capture(TileEntity target, EntityPlayer player) {
        requireFrozen();
        Objects.requireNonNull(target, "Block entity");
        var result = new NBTTagCompound();
        var providers = new NBTTagCompound();
        boolean replaceDefaults = false;
        for (var registration : blockEntities.values()) {
            if (!registration.type().isInstance(target)) continue;
            registration.capture(target, player, providers);
            replaceDefaults |= registration.registration().mode() == Mode.REPLACE;
        }
        if (!machines.isEmpty() && target instanceof MachineControllerHost host) {
            var type = host.type().id();
            var registration = machines.get(type);
            if (registration != null) {
                registration.capture(host, player, providers);
                result.setString(MACHINE_TYPE, type.toString());
                replaceDefaults |= registration.mode() == Mode.REPLACE;
            }
        }
        result.setBoolean(REPLACE_DEFAULTS, replaceDefaults);
        result.setTag(PROVIDERS, providers);
        return result;
    }

    /**
     * Suppresses only PE's built-in information. Other registered providers and AE's own tooltip remain visible.
     */
    public boolean replacesDefaults(NBTTagCompound captured) {
        return Objects.requireNonNull(captured, "Captured tooltip data").getBoolean(REPLACE_DEFAULTS);
    }

    /**
     * Body providers must read captured values from context.serverData(), without querying live machine state.
     */
    public void buildTooltip(TileEntity target, TooltipContext context, TooltipBuilder tooltip) {
        requireFrozen();
        Objects.requireNonNull(target, "Block entity");
        Objects.requireNonNull(context, "Tooltip context");
        Objects.requireNonNull(tooltip, "Tooltip builder");
        var providers = context.serverData().getCompoundTag(PROVIDERS);
        for (var registration : blockEntities.values()) {
            if (registration.type().isInstance(target)) registration.buildTooltip(target, context, tooltip, providers);
        }
        if (target instanceof MachineControllerHost host && context.serverData().hasKey(MACHINE_TYPE, Constants.NBT.TAG_STRING)) {
            var type = new ResourceLocation(context.serverData().getString(MACHINE_TYPE));
            var registration = machines.get(type);
            if (registration == null)
                throw new IllegalStateException("Unregistered captured tooltip machine type: " + type);
            registration.buildTooltip(host, context, tooltip, providers);
        }
    }

    public enum Mode {APPEND, REPLACE}

    private record Registration<T>(String scope, Mode mode, ServerDataProvider<? super T> dataProvider,
                                   BodyProvider<? super T> bodyProvider) {
        private Registration {
            Objects.requireNonNull(mode, "Display mode");
            Objects.requireNonNull(dataProvider, "Server data provider");
            Objects.requireNonNull(bodyProvider, "Tooltip body provider");
        }

        private void capture(T target, EntityPlayer player, NBTTagCompound providers) {
            var data = new NBTTagCompound();
            dataProvider.provideServerData(player, target, data);
            providers.setTag(scope, data);
        }

        private void buildTooltip(T target, TooltipContext context, TooltipBuilder tooltip, NBTTagCompound providers) {
            if (providers.hasKey(scope, Constants.NBT.TAG_COMPOUND)) {
                var scopedContext = new TooltipContext(providers.getCompoundTag(scope), context.hitLocation(), context.player());
                bodyProvider.buildTooltip(target, scopedContext, tooltip);
            }
        }
    }

    private record BlockEntityRegistration<T extends TileEntity>(Class<T> type, Registration<T> registration) {
        private void capture(TileEntity target, EntityPlayer player, NBTTagCompound providers) {
            registration.capture(type.cast(target), player, providers);
        }

        private void buildTooltip(TileEntity target, TooltipContext context, TooltipBuilder tooltip, NBTTagCompound providers) {
            registration.buildTooltip(type.cast(target), context, tooltip, providers);
        }
    }
}
