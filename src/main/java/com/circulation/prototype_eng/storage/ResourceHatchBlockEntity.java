package com.circulation.prototype_eng.storage;

import ae2.api.AECapabilities;
import ae2.api.behaviors.GenericInternalInventoryAdapters;
import ae2.api.stacks.AEItemKey;
import ae2.api.stacks.AEKeyType;
import ae2.api.stacks.AEKeyTypes;
import ae2.api.stacks.GenericStack;
import ae2.api.util.AEColor;
import ae2.items.misc.GenericResourcePackageItem;
import ae2.tile.AEBaseTile;
import com.circulation.prototype_eng.HatchConfig;
import com.circulation.prototype_eng.api.HatchCapabilities;
import com.circulation.prototype_eng.api.gui.ResourceHatchGuiHost;
import com.circulation.prototype_eng.api.storage.FluidHatchSettings;
import com.circulation.prototype_eng.api.storage.HatchConfiguration;
import com.circulation.prototype_eng.api.storage.HatchMode;
import com.circulation.prototype_eng.api.storage.HatchReconfigurationStatus;
import com.circulation.prototype_eng.api.storage.HatchTier;
import com.circulation.prototype_eng.api.storage.ReconfigurableHatch;
import com.circulation.prototype_eng.api.storage.ResourceHatchConfiguration;
import com.circulation.prototype_eng.api.storage.ResourceHatchGrouping;
import com.circulation.prototype_eng.api.storage.ResourceHatchSettings;
import com.circulation.prototype_eng.api.storage.ResourceInputGroup;
import com.circulation.prototype_eng.structure.tool.BuilderDropRecovery;
import io.netty.buffer.ByteBuf;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.Reference2LongArrayMap;
import it.unimi.dsi.fastutil.objects.Reference2LongMaps;
import it.unimi.dsi.fastutil.objects.Reference2ObjectMap;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.items.CapabilityItemHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.util.List;

public class ResourceHatchBlockEntity extends AEBaseTile implements ResourceHatchGrouping, ResourceHatchGuiHost, FluidHatchSettings, ResourceHatchSettings, ReconfigurableHatch {
    private static final VarHandle STORAGE_DIRTY;

    static {
        try {
            STORAGE_DIRTY = MethodHandles.lookup().findVarHandle(ResourceHatchBlockEntity.class, "storageDirty", boolean.class);
        } catch (ReflectiveOperationException failure) {
            throw new ExceptionInInitializerError(failure);
        }
    }

    private final Reference2ObjectMap<Capability<?>, Object> adapters = new Reference2ObjectOpenHashMap<>();
    private final HatchConfigurationRequest configurationRequest = new HatchConfigurationRequest();
    private final HatchAutoTransfer autoTransfer = new HatchAutoTransfer();
    @SuppressWarnings("unused") // Worker writes and server-tick drains use STORAGE_DIRTY.
    private boolean storageDirty;
    private HatchMode mode;
    private HatchTier tier;
    private ResourceHatchConfiguration effective;
    private long observedTargetRevision = -1;
    private boolean configurationNotification;
    private BufferedResourceHatch hatch;
    private HatchInventoryPort port;
    private HatchFluidHandler fluids;
    private volatile AEColor resourceColor = AEColor.TRANSPARENT;
    private boolean autoInput;
    private boolean autoOutput;
    private volatile long maxFluidInputRate;
    private volatile long maxFluidOutputRate;

    public ResourceHatchBlockEntity() {
        this(HatchMode.INPUT);
    }

    public ResourceHatchBlockEntity(HatchMode mode) {
        this(mode, HatchTier.LV1);
    }

    public ResourceHatchBlockEntity(HatchMode mode, HatchTier tier) {
        this.mode = mode;
        this.tier = tier;
    }

    private static void addResourceDrops(List<GenericStack> contents, List<ItemStack> drops, World world, BlockPos position) {
        for (int index = 0; index < contents.size(); index++) {
            var stack = contents.get(index);
            // AEItemKey limits the drop list and can overflow when rounding a long balance to stacks.
            if (stack.what() instanceof AEItemKey item
                && stack.amount() > (long) Math.max(1, item.getMaxStackSize()) * Math.max(0, 500 - drops.size()))
                GenericResourcePackageItem.addDrop(stack.what(), stack.amount(), drops);
            else stack.what().addDrops(stack.amount(), drops, world, position);
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        observeConfigurationTarget();
    }

    @Override
    public AEBaseTile blockEntity() {
        return this;
    }

    @Override
    public AEColor resourceColor() {
        return resourceColor;
    }

    @Override
    public void setResourceColor(AEColor color) {
        if (world instanceof WorldServer serverWorld && !serverWorld.isCallingFromMinecraftThread())
            throw new IllegalStateException("Resource group changes require the server owner");
        if (resourceColor == color) return;
        updateColor(color);
        markDirty();
    }

    private void updateColor(AEColor color) {
        resourceColor = color;
        if (hatch != null) hatch.setInputGroup(new ResourceInputGroup(color));
    }

    @Override
    public boolean canBeRotated() {
        return false;
    }

    @Override
    public BufferedResourceHatch storage() {
        if (hatch == null) {
            hatch = new BufferedResourceHatch(effectiveConfiguration(), this::requestStorageSave);
            if (resourceColor != AEColor.TRANSPARENT) hatch.setInputGroup(new ResourceInputGroup(resourceColor));
            port = new HatchInventoryPort(hatch, true, true);
            fluids = new HatchFluidHandler(hatch, this);
            if (isInvalid()) {
                hatch.invalidate();
            }
        }
        return hatch;
    }

    private void requestStorageSave() {
        STORAGE_DIRTY.setRelease(this, true);
    }

    @Override
    public void update() {
        super.update();
        observeConfigurationTarget();
        queueConfiguration();
        if ((mode.hasInput() && autoInput || mode.hasOutput() && autoOutput) && !world.isRemote)
            autoTransfer.tickResources(this);
        flushStorageChanges();
        notifyConfiguration();
    }

    private void flushStorageChanges() {
        if (world != null && !world.isRemote && (boolean) STORAGE_DIRTY.getAndSet(this, false)) {
            markDirty();
        }
    }

    public HatchMode mode() {
        return mode;
    }

    public HatchTier tier() {
        return tier;
    }

    @SuppressWarnings({"unused", "DataFlowIssue"})
    // Public downstream layout query; the default GUI reads each side's actual size.
    public int slotsPerSide() {
        if (effective == null) return HatchConfig.slotsPerSide(tier, mode);
        return (effective.input() == null ? effective.output() : effective.input()).slots();
    }

    @Override
    public ResourceHatchConfiguration effectiveConfiguration() {
        if (effective == null) effective = HatchConfig.resourceConfiguration(tier, mode);
        return effective;
    }

    @Override
    public HatchReconfigurationStatus configurationStatus() {
        return configurationRequest.status();
    }

    @Override
    public HatchReconfigurationStatus requestConfiguration(HatchConfiguration configuration) {
        var boundary = configurationBoundary();
        if (boundary != null) boundary.requireOwner();
        if (!(configuration instanceof ResourceHatchConfiguration resource) || resource.mode() != mode)
            throw new IllegalArgumentException("Resource profile must preserve physical hatch direction");
        configurationRequest.accept(resource, effectiveConfiguration());
        observedTargetRevision = HatchConfig.targetRevision();
        queueConfiguration(boundary);
        return configurationRequest.status();
    }

    private void observeConfigurationTarget() {
        if (world != null && !world.isRemote && !isInvalid() && observedTargetRevision != HatchConfig.targetRevision())
            requestConfiguration(HatchConfig.resourceConfiguration(tier, mode));
    }

    /**
     * Addon hosts may supply an owner scheduler while preserving the public request admission checks.
     */
    protected @Nullable HatchConfigurationRequest.Boundary configurationBoundary() {
        return world == null ? null : HatchConfigurationRequest.boundary(this);
    }

    private void queueConfiguration() {
        if (!configurationRequest.needsQueue() || isInvalid() || world != null && world.isRemote) return;
        queueConfiguration(configurationBoundary());
    }

    private void queueConfiguration(@Nullable HatchConfigurationRequest.Boundary boundary) {
        configurationRequest.queue(boundary, this::applyConfiguration, () -> {
            configurationNotification = true;
            requestStorageSave();
            notifyConfiguration();
        });
    }

    @SuppressWarnings("DataFlowIssue")
    private HatchReplacement applyConfiguration() {
        var target = (ResourceHatchConfiguration) configurationRequest.target();
        var old = storage();
        return old.replace(target, this::requestStorageSave,
            () -> hatch == old && configurationRequest.target() == target && !isInvalid(), candidate -> {
                var nextPort = new HatchInventoryPort(candidate, true, true);
                var nextFluids = new HatchFluidHandler(candidate, this);
                return () -> {
                    candidate.setInputGroup(new ResourceInputGroup(resourceColor));
                    hatch = candidate;
                    effective = target;
                    port = nextPort;
                    fluids = nextFluids;
                    adapters.clear();

                };
            });
    }

    private void notifyConfiguration() {
        if (!configurationNotification || world == null || world.isRemote) return;
        markDirty();
        var state = world.getBlockState(pos);
        world.notifyBlockUpdate(pos, state, state, 3);
        configurationNotification = false;
    }

    @Override
    public boolean autoInput() {
        return autoInput;
    }

    @Override
    public boolean autoOutput() {
        return autoOutput;
    }

    @Override
    public void setAutoInput(boolean value) {
        if (autoInput != value) {
            autoInput = value;
            markDirty();
        }
    }

    @Override
    public void setAutoOutput(boolean value) {
        if (autoOutput != value) {
            autoOutput = value;
            markDirty();
        }
    }

    @Override
    public long maxFluidInputRate() {
        return maxFluidInputRate;
    }

    @Override
    public long maxFluidOutputRate() {
        return maxFluidOutputRate;
    }

    @Override
    public void setMaxFluidInputRate(long value) {
        long next = Math.max(0, value);
        if (next != maxFluidInputRate) {
            maxFluidInputRate = next;
            markDirty();
        }
    }

    @Override
    public void setMaxFluidOutputRate(long value) {
        long next = Math.max(0, value);
        if (next != maxFluidOutputRate) {
            maxFluidOutputRate = next;
            markDirty();
        }
    }

    @Override
    public boolean hasCapability(@NotNull Capability<?> capability, @Nullable EnumFacing side) {
        if (!isInvalid() && (capability == HatchCapabilities.RESOURCE
            || capability == AECapabilities.ME_STORAGE || capability == AECapabilities.GENERIC_INTERNAL_INV
            || capability == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY
            || GenericInternalInventoryAdapters.hasAdapter(capability))) {
            return true;
        }
        return super.hasCapability(capability, side);
    }

    @Override
    @Nullable
    @SuppressWarnings("unchecked")
    public <T> T getCapability(@NotNull Capability<T> capability, @Nullable EnumFacing side) {
        if (!isInvalid()) {
            BufferedResourceHatch storage = storage();
            if (capability == HatchCapabilities.RESOURCE) {
                return HatchCapabilities.RESOURCE.cast(storage);
            }
            if (capability == AECapabilities.ME_STORAGE) {
                return AECapabilities.ME_STORAGE.cast(storage.automation());
            }
            if (capability == AECapabilities.GENERIC_INTERNAL_INV) {
                return AECapabilities.GENERIC_INTERNAL_INV.cast(port);
            }
            if (capability == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY) {
                return CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY.cast(fluids);
            }
            Object adapter = adapters.get(capability);
            if (adapter == null && GenericInternalInventoryAdapters.hasAdapter(capability)) {
                adapter = capability == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY
                    ? new HatchItemHandler(port) : GenericInternalInventoryAdapters.getCapability(port, capability);
                if (adapter != null) {
                    adapters.put(capability, adapter);
                }
            }
            if (adapter != null) {
                return (T) adapter;
            }
        }
        return super.getCapability(capability, side);
    }

    @Override
    public void saveAdditional(@NotNull NBTTagCompound tag) {
        saveSettings(tag);
        storage().save(tag);
    }

    private void saveSettings(NBTTagCompound tag) {
        super.saveAdditional(tag);
        tag.setString("ResourceColor", resourceColor.name());
        tag.setString("Mode", mode.name());
        tag.setInteger("Tier", tier.level());
        tag.setTag("EffectiveProfile", HatchConfigurationNbt.resource(effectiveConfiguration()));
        tag.removeTag("Slots");
        tag.removeTag("Capacities");
        tag.setBoolean("AutoInput", autoInput);
        tag.setBoolean("AutoOutput", autoOutput);
        tag.setLong("MaxFluidInRate", maxFluidInputRate);
        tag.setLong("MaxFluidOutRate", maxFluidOutputRate);
    }

    /**
     * Only settings travel with the hatch item; AE's additional-drop hook owns stored resources.
     */
    public NBTTagCompound saveForItemDrop() {
        var tag = new NBTTagCompound();
        saveSettings(tag);
        if (mode.hasInput()) tag.setTag("Input", new NBTTagList());
        if (mode.hasOutput()) tag.setTag("Output", new NBTTagList());
        return tag;
    }

    @Override
    @SuppressWarnings("DataFlowIssue")
    public void addAdditionalDrops(List<ItemStack> drops) {
        super.addAdditionalDrops(drops);
        if (world == null || world.isRemote) return;
        var removalWorld = world;
        var removalPosition = pos.toImmutable();
        var server = removalWorld.getMinecraftServer();
        var destination = BuilderDropRecovery.destination(removalWorld, removalPosition);
        var contents = storage().removeForDrops(deferred -> {
            Runnable deliver = () -> {
                var delayed = new ObjectArrayList<ItemStack>();
                addResourceDrops(deferred, delayed, removalWorld, removalPosition);
                destination.accept(delayed);
            };
            if (server.isCallingFromMinecraftThread()) deliver.run();
            else server.addScheduledTask(deliver);
        });
        addResourceDrops(contents, drops, removalWorld, removalPosition);
    }

    @Override
    public void loadTag(@NotNull NBTTagCompound tag) {
        if (hasTransferReservation())
            throw new IllegalStateException("Cannot reload resource hatch with an unresolved external transfer");
        var nextColor = tag.hasKey("ResourceColor") ? AEColor.valueOf(tag.getString("ResourceColor")) : AEColor.TRANSPARENT;
        boolean modern = tag.hasKey("EffectiveProfile");
        var nextMode = modern || tag.hasKey("Mode") ? HatchMode.valueOf(tag.getString("Mode")) : mode;
        var nextTier = modern || tag.hasKey("Tier") ? HatchTier.of(tag.getInteger("Tier")) : tier;
        if (modern) {
            if (!nextMode.hasInput() && tag.hasKey("Input") || !nextMode.hasOutput() && tag.hasKey("Output"))
                throw new IllegalArgumentException("Saved resource sides differ from physical hatch direction");
        }
        boolean nextAutoInput = tag.getBoolean("AutoInput");
        boolean nextAutoOutput = tag.getBoolean("AutoOutput");
        ResourceHatchConfiguration profile;
        if (modern) {
            profile = HatchConfigurationNbt.resource(tag.getCompoundTag("EffectiveProfile"), nextMode);
        } else if (tag.hasKey("Slots") || tag.hasKey("Capacities")) {
            var side = HatchConfigurationNbt.resourceSide(tag);
            profile = new ResourceHatchConfiguration(nextMode.hasInput() ? side : null, nextMode.hasOutput() ? side : null);
        } else {
            profile = HatchConfig.resourceConfiguration(nextTier, nextMode);
        }
        long nextInputRate = HatchConfigurationNbt.nonnegative(tag, "MaxFluidInRate");
        long nextOutputRate = HatchConfigurationNbt.nonnegative(tag, "MaxFluidOutRate");
        var changes = new HatchStorageChanges(this::requestStorageSave);
        var candidate = new BufferedResourceHatch(profile, changes);
        candidate.load(tag);
        var nextPort = new HatchInventoryPort(candidate, true, true);
        var nextFluids = new HatchFluidHandler(candidate, this);
        if (isInvalid()) candidate.invalidate();
        if (hatch != null) hatch.invalidate();
        super.loadTag(tag);

        mode = nextMode;
        tier = nextTier;
        effective = profile;
        resourceColor = nextColor;
        candidate.setInputGroup(new ResourceInputGroup(nextColor));
        hatch = candidate;
        port = nextPort;
        fluids = nextFluids;

        adapters.clear();
        autoInput = nextAutoInput;
        autoOutput = nextAutoOutput;
        maxFluidInputRate = nextInputRate;
        maxFluidOutputRate = nextOutputRate;
        configurationRequest.reset();
        observedTargetRevision = -1;
        changes.enable();
    }

    @Override
    protected void setRemoved() {

        if (hatch != null) {
            hatch.invalidate();
        }
        flushStorageChanges();
        adapters.clear();
        super.setRemoved();
    }

    @Override
    protected void onChunkUnloaded() {

        if (hatch != null) {
            hatch.invalidate();
        }
        flushStorageChanges();
        adapters.clear();
        super.onChunkUnloaded();
    }

    @Override
    protected void clearRemoved() {
        super.clearRemoved();
        if (hasTransferReservation()) return;
        if (hatch != null && !hatch.isValid()) {
            // A reattached tile gets new views; previously returned capability references stay invalid.
            var saved = new NBTTagCompound();
            saveAdditional(saved);
            loadTag(saved);
        }
    }

    private boolean hasTransferReservation() {
        return hatch != null && hatch.hasTransferReservation();
    }

    @Override
    protected void writeToStream(ByteBuf buffer) {
        super.writeToStream(buffer);
        var data = new PacketBuffer(buffer);
        data.writeByte(tier.level());
        data.writeByte(resourceColor.ordinal());
        data.writeBoolean(autoInput);
        data.writeBoolean(autoOutput);
        data.writeVarLong(maxFluidInputRate);
        data.writeVarLong(maxFluidOutputRate);
        // The effective layout may differ from the server defaults if a requested shrink is blocked.
        var profile = effectiveConfiguration();
        data.writeByte(mode.ordinal());
        if (profile.input() != null) writeSide(data, profile.input());
        if (profile.output() != null) {
            boolean shared = profile.output().equals(profile.input());
            if (mode == HatchMode.MIXED) data.writeBoolean(shared);
            if (!shared) writeSide(data, profile.output());
        }
    }

    private static void writeSide(PacketBuffer data, ResourceHatchConfiguration.Side side) {
        data.writeVarInt(side.slots());
        var basis = side.basis();
        data.writeVarLong(basis == null ? 0 : basis.itemEquivalent());
        var amounts = basis == null ? side.capacities() : basis.ratios();
        data.writeVarInt(amounts.size());
        var entries = Reference2LongMaps.fastIterator(amounts);
        while (entries.hasNext()) {
            var entry = entries.next();
            data.writeResourceLocation(entry.getKey().getId());
            data.writeVarLong(entry.getLongValue());
        }
    }

    private static ResourceHatchConfiguration.Side readSide(PacketBuffer data) {
        int slots = data.readVarInt();
        long units = data.readVarLong();
        int count = data.readVarInt();
        if (count <= 0 || count > data.readableBytes() / 2)
            throw new IllegalArgumentException("Invalid resource hatch type count");
        var capacities = new Reference2LongArrayMap<AEKeyType>(count);
        var ratios = units == 0 ? null : new Reference2LongArrayMap<AEKeyType>(count);
        for (int index = 0; index < count; index++) {
            var id = data.readResourceLocation();
            var type = AEKeyTypes.get(id);
            if (type == null) throw new IllegalArgumentException("Unknown resource hatch type " + id);
            long amount = data.readVarLong();
            if (ratios != null) {
                ratios.put(type, amount);
                amount = Math.multiplyExact(units, amount);
            }
            if (capacities.put(type, amount) != 0) throw new IllegalArgumentException("Duplicate resource hatch type");
        }
        return new ResourceHatchConfiguration.Side(slots, capacities,
            ratios == null ? null : new ResourceHatchConfiguration.CapacityBasis(units, ratios));
    }

    @Override
    protected boolean readFromStream(ByteBuf buffer) {
        boolean redraw = super.readFromStream(buffer);
        var data = new PacketBuffer(buffer);
        var nextTier = HatchTier.of(data.readUnsignedByte());
        var nextColor = AEColor.VALUES[data.readUnsignedByte()];
        boolean nextAutoInput = data.readBoolean();
        boolean nextAutoOutput = data.readBoolean();
        long inputRate = data.readVarLong();
        long outputRate = data.readVarLong();
        var nextMode = HatchMode.VALUES[data.readUnsignedByte()];
        var input = nextMode.hasInput() ? readSide(data) : null;
        var output = !nextMode.hasOutput() ? null : nextMode == HatchMode.MIXED && data.readBoolean() ? input : readSide(data);
        var profile = new ResourceHatchConfiguration(input, output);
        if (tier != nextTier || !profile.equals(effective)) {
            if (hatch != null) hatch.invalidate();
            hatch = null;
            port = null;
            fluids = null;
            adapters.clear();
            tier = nextTier;
            mode = nextMode;
            effective = profile;
            redraw = true;
        }
        if (resourceColor != nextColor) {
            updateColor(nextColor);
            redraw = true;
        }
        autoInput = nextAutoInput;
        autoOutput = nextAutoOutput;
        maxFluidInputRate = inputRate;
        maxFluidOutputRate = outputRate;
        return redraw;
    }
}
