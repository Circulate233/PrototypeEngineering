package com.circulation.prototype_eng.machine;

import ae2.api.orientation.BlockOrientation;
import ae2.api.orientation.RelativeSide;
import ae2.api.stacks.AEKey;
import ae2.tile.AEBaseTile;
import com.circulation.prototype_eng.PrototypeEngineering;
import com.circulation.prototype_eng.api.component.ComponentMap;
import com.circulation.prototype_eng.api.machine.ControllerInventory;
import com.circulation.prototype_eng.api.machine.MachineControllerBlockHost;
import com.circulation.prototype_eng.api.machine.MachineControllerHost;
import com.circulation.prototype_eng.api.machine.MachineInstance;
import com.circulation.prototype_eng.api.machine.MachineType;
import com.circulation.prototype_eng.api.machine.MachineTypeRegistry;
import com.circulation.prototype_eng.api.machine.event.ControllerInventoryEvent;
import com.circulation.prototype_eng.api.machine.identity.MachineOwnership;
import com.circulation.prototype_eng.api.machine.identity.PersistentMachineIdentity;
import com.circulation.prototype_eng.api.machine.lifecycle.MachineController;
import com.circulation.prototype_eng.api.machine.lifecycle.MachineLifecycle;
import com.circulation.prototype_eng.api.machine.lifecycle.MachineLifecycleEvent;
import com.circulation.prototype_eng.api.machine.lifecycle.MachineLifecycleRegistry;
import com.circulation.prototype_eng.api.machine.render.MachineAnimationState;
import com.circulation.prototype_eng.api.machine.render.MachineRenderSnapshot;
import com.circulation.prototype_eng.api.structure.StructureCatalogView;
import com.circulation.prototype_eng.api.structure.StructureConfiguration;
import com.circulation.prototype_eng.api.structure.StructureMatch;
import com.circulation.prototype_eng.machine.data.MachineDataSnapshot;
import com.circulation.prototype_eng.machine.data.MachineDataSnapshots;
import com.circulation.prototype_eng.machine.render.ControllerRenderChunks;
import com.circulation.prototype_eng.machine.render.ControllerRenderSnapshots;
import com.circulation.prototype_eng.machine.render.ControllerRenderSync;
import com.circulation.prototype_eng.scheduler.ServerTaskSchedulers;
import com.circulation.prototype_eng.scheduler.TaskScheduler;
import com.circulation.prototype_eng.structure.reload.ServerStructureReloads;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.Mirror;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.UnaryOperator;

/**
 * Empty construction/read never assembles. The next server update observes the final placement/NBT
 * after Forge's cancellation window. A reattached dormant tile owns a new controller generation.
 */
@SuppressWarnings("resource") // FML owns the shared server scheduler, never an individual tile.
public class MachineControllerBlockEntity extends AEBaseTile implements MachineControllerHost {
    private final ControllerInventory controllerInventory = new ControllerInventory(this::controllerInventoryChanged, this::controllerInserted, this::controllerExtracted);
    private final UUID dataSession = UUID.randomUUID();
    private final MachineDataSnapshots dataSnapshots = new MachineDataSnapshots();
    private MachineType type;
    private BlockOrientation orientation = BlockOrientation.NORTH_UP;
    @Nullable
    private NBTTagCompound pendingRuntime;
    @Nullable
    private MachineController controller;
    @Nullable
    private ControllerLifecycleHost host;
    @Nullable
    private ControllerStructureUpdates structures;
    @Nullable
    private Placement placement;
    @Nullable
    private ControllerDisplayData display;
    @Nullable
    private ControllerDisplayData serverDisplay;
    @Nullable
    private MachineRenderSnapshot serverRender;
    private List<ControllerRenderChunks.Part> renderParts = List.of();
    private List<ControllerRenderChunks.Part> dataParts = List.of();
    @Nullable
    private MachineDataSnapshot serverDataSnapshot;
    @Nullable
    private ControllerDisplayData serverDataDisplay;
    @Nullable
    private MachineDataSnapshot clientDataSnapshot;
    @Nullable
    private ControllerDisplayData clientDataDisplay;
    private long clientDataRevision;
    private long clientDataGeneration;
    @Nullable
    private Object clientDataConnection;
    private ControllerRenderChunks.Assembler dataAssembler = new ControllerRenderChunks.Assembler();
    @Nullable
    private MachineInstance renderMachine;
    @Nullable
    private StructureConfiguration renderConfiguration;
    @Nullable
    private StructureMatch renderMatch;
    @Nullable
    private MachineAnimationState.Snapshot renderAnimation;
    @Nullable
    private StructureCatalogView renderCatalog;
    private List<ComponentMap.SavedBinding<MachineInstance, ?>> renderBindings = List.of();
    private boolean wantsLoad;
    private boolean queuedLoad;
    private boolean replacementData;
    private Object attachmentEpoch = new Object();
    private boolean changingState;
    private boolean controllerDestroyed;
    private boolean updated;
    private boolean tickQueued;
    private long lastTick;
    private long displayGeneration;
    private long displaySequence;

    @SuppressWarnings("unused") // Forge's registered TileEntity factory invokes the public no-arg constructor.
    public MachineControllerBlockEntity() {
    }

    public MachineControllerBlockEntity(MachineType type, BlockOrientation orientation) {
        this.type = type;
        this.orientation = orientation;
    }

    @Override
    public @NotNull AxisAlignedBB getRenderBoundingBox() {
        return PrototypeEngineering.proxy.controllerRenderBounds(this);
    }

    @Override
    public double getMaxRenderDistanceSquared() {
        var bounds = getRenderBoundingBox();
        double x = Math.max(Math.abs(bounds.minX - pos.getX()), Math.abs(bounds.maxX - pos.getX()));
        double y = Math.max(Math.abs(bounds.minY - pos.getY()), Math.abs(bounds.maxY - pos.getY()));
        double z = Math.max(Math.abs(bounds.minZ - pos.getZ()), Math.abs(bounds.maxZ - pos.getZ()));
        double distance = 64 + Math.sqrt(x * x + y * y + z * z);
        return distance * distance;
    }

    @Override
    public AEBaseTile blockEntity() {
        return this;
    }

    @Override
    public ControllerInventory controllerInventory() {
        return controllerInventory;
    }

    @Override
    @SuppressWarnings("DataFlowIssue")
    public int refreshControllerInventorySlots() {
        requireServer();
        var current = machine();
        if (current != null && current.lifecycle().retired()) current = null;
        if (current != null) current.requirePersistenceBoundary();
        int count = type().controllerInventorySlots(current);
        controllerInventory.setAvailableSlots(count);
        return count;
    }

    private void controllerInventoryChanged() {
        var current = machine();
        if (current != null) current.requestRecipeScan();
        markDirty();
    }

    private void controllerInserted(AEKey key, long amount, int slot) {
        controllerInventoryChanged(key, amount, slot, true);
    }

    private void controllerExtracted(AEKey key, long amount, int slot) {
        controllerInventoryChanged(key, amount, slot, false);
    }

    private void controllerInventoryChanged(AEKey key, long amount, int slot, boolean insertion) {
        requireServer();
        var original = machine();
        if (original == null) return;
        var lifecycle = Objects.requireNonNull(original.lifecycle(), "Attached controller has no lifecycle");
        if (lifecycle.retired()) return;
        var epoch = attachmentEpoch;
        scheduler().runAtBoundary(() -> {
            if (epoch != attachmentEpoch || machine() != original || lifecycle.retired()) return;
            var event = insertion
                ? new ControllerInventoryEvent.Insert(original, key, amount, slot)
                : new ControllerInventoryEvent.Extract(original, key, amount, slot);
            type().dispatchEvent(event);
        });
    }

    @Override
    public void addAdditionalDrops(List<ItemStack> drops) {
        super.addAdditionalDrops(drops);
        controllerInventory.forEachStored((stack, _) ->
            stack.what().addDrops(stack.amount(), drops, world, pos));
    }

    @Override
    public void clearContent() {
        super.clearContent();
        controllerInventory.clear();
    }

    @Override
    public EnumFacing getForward() {
        return orientation().getSide(RelativeSide.FRONT);
    }

    @Override
    public EnumFacing getUp() {
        return orientation().getSide(RelativeSide.TOP);
    }

    @Override
    public BlockOrientation getOrientation() {
        return orientation();
    }

    @Override
    public IBlockState applyOrientationToBlockState(IBlockState state) {
        return state.getBlock() instanceof MachineControllerBlockHost block ? block.state(state, orientation()) : state;
    }

    @Override
    public void setOrientation(EnumFacing forward, EnumFacing up) {
        orient(BlockOrientation.get(forward, up));
    }

    @Nullable
    public MachineInstance machine() {
        return controller == null ? null : controller.machine();
    }

    @Override
    @Nullable
    public PersistentMachineIdentity savedIdentity() {
        requireServer();
        var current = machine();
        if (current != null && !replacementData) {
            var elements4 = current.components().assemblyBindings();
            for (int index4 = 0; index4 < elements4.size(); index4++) {
                var binding = elements4.get(index4);
                if (binding.component() instanceof MachineOwnership ownership) {
                    return ownership.identity();
                }
            }
            return null;
        }
        var saved = controller != null && !replacementData ? controller.save() : pendingRuntime;
        return saved == null ? null : MachineTypeRegistry.INSTANCE.assembly(type()).savedIdentity(saved);
    }

    public MachineType type() {
        return type;
    }

    /**
     * The callback runs on the server after accepted workers join; recheck the open container there.
     */
    public void readGuiAtBoundary(Runnable read) {
        scheduler().runAtBoundary(read);
    }

    public BlockOrientation orientation() {
        return orientation;
    }

    @SuppressWarnings("DataFlowIssue")
    public boolean formed() {
        if (world != null && world.isRemote) {
            return display != null && display.formed();
        }
        var machine = machine();
        return machine != null && machine.lifecycle().formed();
    }

    @Override
    protected void clearRemoved() {
        super.clearRemoved();
        wantsLoad = true;
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (world.isRemote) resetClientData();
        wantsLoad = true;
        updated = false;
    }

    @Override
    @SuppressWarnings("DataFlowIssue")
    public void update() {
        super.update();
        if (world.isRemote || !wantsLoad) {
            return;
        }
        long now = world.getTotalWorldTime();
        if (updated && lastTick == now) {
            return;
        }
        updated = true;
        lastTick = now;
        ServerTaskSchedulers.queueControllerDataDirty(world.getMinecraftServer(), this);
        tickQueued = true;
        var machine = machine();
        if (controller == null || machine != null && machine.lifecycle().retired()) {
            if (!queuedLoad) {
                queuedLoad = true;
                scheduler().runAtBoundary(this::attachAtBoundary);
            }
        }
        machine = machine();
        // Observe typed state only after the scheduler joins this machine's workers.
        var observedEpoch = attachmentEpoch;
        Runnable observe = () -> {
            if (observedEpoch == attachmentEpoch && wantsLoad && isAttached()) observeRenderState();
        };
        if (structures != null && machine != null && !machine.lifecycle().retired()) {
            structures.enqueueTick(now, observe);
        } else scheduler().runAtBoundary(observe);
        // The queued native save mark follows this tick's actual scheduler worker join.
    }

    long sampledWorldTick() {
        return tickQueued && updated ? lastTick : Long.MIN_VALUE;
    }

    public void markControllerDataDirty(boolean afterTick) {
        requireServer();
        if (afterTick) tickQueued = false;
        if (afterTick && (!wantsLoad || !updated || lastTick != world.getTotalWorldTime())) return;
        if (isAttached()) markDirty();
    }

    /**
     * Actual creation hook used by normal attachment and terminal cleanup.
     */
    protected ControllerLifecycleHost createLifecycleHost(ResourceLocation type, @Nullable UUID player,
                                                          @Nullable ResourceLocation blockId) {
        return ControllerLifecycleHost.nativeHost(type, this, player, blockId);
    }

    @SuppressWarnings("DataFlowIssue")
    private void attachAtBoundary() {
        queuedLoad = false;
        if (!wantsLoad || !isAttached()) {
            return;
        }
        var type = type();
        if (controller != null) {
            var previous = controller.machine();
            if (previous != null && !previous.lifecycle().retired()) {
                return;
            }
            if (!replacementData && previous != null) {
                pendingRuntime = controller.save();
            }
            controller = null;
            structures = null;
            host = null;
            placement = null;
            displayGeneration = 0;
            serverDisplay = null;
            serverRender = null;
            renderParts = List.of();
            dataParts = List.of();
            serverDataSnapshot = null;
            dataSnapshots.clear();
            attachmentEpoch = new Object();
        }
        UUID actor = null;
        if (placement != null) {
            if (placement.world != world || !placement.position.equals(pos) || placement.type != type) {
                throw new IllegalStateException("Placement does not belong to this controller attachment");
            }
            actor = placement.player;
            placement = null;
        }
        var bound = createLifecycleHost(type.id(), actor, world.getBlockState(pos).getBlock().getRegistryName());
        var created = new MachineController(MachineTypeRegistry.INSTANCE.assembly(type), bound, scheduler());
        host = bound;
        controller = created;
        // load queues behind this owner action. Only its following boundary action may use the machine.
        created.load(pendingRuntime);
        scheduler().runAtBoundary(() -> {
            if (controller != created || !wantsLoad || !isAttached()) {
                created.unload(MachineLifecycleEvent.UnloadReason.INVALIDATED);
                return;
            }
            var machine = created.machine();
            if (machine == null) {
                // A previously queued stop can cancel load while vanilla revalidates this same tile.
                controller = null;
                host = null;
                return;
            }
            if (machine.lifecycle().retired()) {
                return;
            }
            try {
                pendingRuntime = null;
                replacementData = false;
                refreshControllerInventorySlots();
                bound.configureStructure(MachineTypeRegistry.INSTANCE.structureCatalog(), MachineTypeRegistry.INSTANCE.structure(type), orientation());
                structures = new ControllerStructureUpdates(created, bound, scheduler(), this::changed);
                structures.firstTickAtBoundary(lastTick);
                applyState();
                changed();
            } catch (RuntimeException | Error failure) {
                wantsLoad = false;
                try {
                    created.unload(MachineLifecycleEvent.UnloadReason.INVALIDATED);
                } catch (RuntimeException | Error cleanup) {
                    if (cleanup != failure) {
                        failure.addSuppressed(cleanup);
                    }
                }
                throw failure;
            }
        });
    }

    /**
     * Capture only the actual placer of this exact tile; no coordinate-wide pending actor cache.
     */
    public void placedBy(EntityLivingBase placer) {
        requireServer();
        if (controller != null || !isAttached()) {
            throw new IllegalStateException("Placement must precede controller assembly");
        }
        var type = type();
        if (placement != null) {
            throw new IllegalStateException("Controller placement was already recorded");
        }
        if (placer instanceof EntityPlayer player && !(player instanceof FakePlayer)) {
            placement = new Placement(world, pos.toImmutable(), type, player.getUniqueID());
        }
    }

    public void orient(BlockOrientation orientation) {
        transformOrientation(_ -> orientation);
    }

    /**
     * Applies a pure relative transform at the owner boundary, using this attachment's latest direction.
     */
    public void transformOrientation(UnaryOperator<BlockOrientation> transformation) {
        requireServer();
        var epoch = attachmentEpoch;
        scheduler().runAtBoundary(() -> {
            if (epoch == attachmentEpoch) {
                changeOrientation(transformation.apply(orientation()));
            }
        });
    }

    @SuppressWarnings("DataFlowIssue")
    private void changeOrientation(BlockOrientation orientation) {
        if (!isAttached() || orientation() == orientation) {
            return;
        }
        if (structures != null) {
            structures.invalidate();
        }
        this.orientation = orientation;
        var machine = machine();
        if (host != null && machine != null && !machine.lifecycle().retired()) {
            host.configureStructure(MachineTypeRegistry.INSTANCE.structureCatalog(), MachineTypeRegistry.INSTANCE.structure(type()), orientation);
        }
        applyState();
        changed();
    }

    private void applyState() {
        var block = requireBlock();
        var current = world.getBlockState(pos);
        var desired = block.state(current, orientation());
        if (desired == current) {
            return;
        }
        changingState = true;
        try {
            if (!world.setBlockState(pos, desired, 3)) {
                throw new IllegalStateException("Controller orientation could not be written");
            }
        } finally {
            changingState = false;
        }
    }

    @Override
    public boolean shouldRefresh(@NotNull World world, @NotNull BlockPos pos, @NotNull IBlockState oldState, @NotNull IBlockState newState) {
        if (oldState.getBlock() != newState.getBlock()) {
            return true;
        }
        if (!world.isRemote && !changingState && newState.getBlock() instanceof MachineControllerBlockHost block) {
            var orientation = block.getOrientation(newState);
            // Record every state transition. Pending A -> original changes must not disappear just
            // because the first request has not updated tile data yet. FIFO actions update both sides.
            if (orientation != block.getOrientation(oldState)) {
                orient(orientation);
            }
        }
        return false;
    }

    @Override
    public void rotate(@NotNull Rotation rotation) {
        transformOrientation(current -> ControllerOrientation.rotate(current, rotation));
    }

    @Override
    public void mirror(@NotNull Mirror mirror) {
        transformOrientation(current -> ControllerOrientation.mirror(current, mirror));
    }

    @SuppressWarnings("unused") // Public downstream convenience entry point.
    public void rotateAround(EnumFacing axis) {
        transformOrientation(current -> current.rotateClockwiseAround(axis));
    }

    @SuppressWarnings("DataFlowIssue")
    public void controllerBroken() {
        if (controllerDestroyed) {
            return;
        }
        var current = machine();
        boolean dormant = controller == null || replacementData
            || current != null && current.lifecycle().state() != MachineLifecycle.State.LOADED;
        if (dormant && type != null) {
            requireServer();
            var assembly = MachineTypeRegistry.INSTANCE.assembly(type);
            var bound = createLifecycleHost(type.id(), null, null);
            var saved = controller != null && !replacementData ? controller.save() : pendingRuntime;
            if (saved != null) {
                scheduler().runAtBoundary(() -> {
                    var identity = assembly.savedIdentity(saved);
                    if (identity != null) {
                        MachineLifecycleRegistry.GLOBAL.unassembledControllerBroken(bound, identity);
                    }
                });
            }
        }
        controllerDestroyed = true;
        wantsLoad = false;
        placement = null;
        attachmentEpoch = new Object();
        if (controller != null && !replacementData) {
            controller.controllerBroken();
        }
    }

    private void stop(MachineLifecycleEvent.UnloadReason reason) {
        wantsLoad = false;
        dataParts = List.of();
        serverDataSnapshot = null;
        dataSnapshots.clear();
        if (controller != null) {
            placement = null;
            controller.unload(reason);
            attachmentEpoch = new Object();
        } else if (!isAttached()) {
            placement = null;
        }
    }

    @Override
    protected void setRemoved() {
        try {
            if (world != null && world.isRemote) {
                resetClientData();
                PrototypeEngineering.proxy.releaseControllerRender(this);
            }
            if (world != null && !world.isRemote) {
                stop(MachineLifecycleEvent.UnloadReason.INVALIDATED);
            }
        } finally {
            super.setRemoved();
        }
    }

    @Override
    protected void onChunkUnloaded() {
        try {
            if (world != null && world.isRemote) {
                resetClientData();
                PrototypeEngineering.proxy.releaseControllerRender(this);
            }
            if (world != null && !world.isRemote) {
                stop(MachineLifecycleEvent.UnloadReason.CHUNK_UNLOAD);
            }
        } finally {
            super.onChunkUnloaded();
        }
    }

    @Override
    @SuppressWarnings("DataFlowIssue")
    public void loadTag(@NotNull NBTTagCompound tag) {
        var decoded = ControllerData.decode(tag.getCompoundTag("Machine"));
        var restoredType = type != null && type.id().equals(decoded.type()) ? type
            : MachineTypeRegistry.INSTANCE.get(decoded.type());
        if (controller != null) {
            requireServer();
            controller.machine().requirePersistenceBoundary();
            // Forge BlockSnapshot.restore also reads running tiles. Retire the quiescent old machine;
            // only a new controller can consume the replacement. Never overwrite live components.
            controller.unload(MachineLifecycleEvent.UnloadReason.INVALIDATED);
            attachmentEpoch = new Object();
            dataParts = List.of();
            serverDataSnapshot = null;
            dataSnapshots.clear();
            placement = null;
            updated = false;
        }
        super.loadTag(tag);
        replacementData = controller != null;
        type = restoredType;
        orientation = decoded.orientation();
        pendingRuntime = decoded.runtime();
        controllerInventory.readFromNBT(tag, "ControllerInventory");
    }

    @Override
    public void saveAdditional(@NotNull NBTTagCompound tag) {
        var runtime = controller != null && !replacementData ? controller.save() : pendingRuntime;
        var saved = new ControllerData(type.id(), orientation, runtime);
        super.saveAdditional(tag);
        tag.setTag("Machine", saved.encode());
        controllerInventory.writeToNBT(tag, "ControllerInventory");
    }

    @SuppressWarnings("DataFlowIssue")
    private void changed() {
        requireServer();
        if (!isAttached()) {
            markDirty();
            return;
        }
        if (displayGeneration == 0) displayGeneration = ControllerDisplayData.newGeneration();
        long previousSequence = displaySequence;
        long nextSequence = Math.incrementExact(previousSequence);
        var epoch = attachmentEpoch;
        var original = machine();
        var originalHost = host;
        var lifecycle = original == null ? null : original.lifecycle();
        boolean loaded = lifecycle != null && lifecycle.state() == MachineLifecycle.State.LOADED && !lifecycle.retired();
        var configuration = loaded && originalHost != null ? originalHost.structureConfiguration() : null;
        var expectedCatalog = configuration == null ? MachineTypeRegistry.INSTANCE.structureCatalog() : configuration.catalog();
        var server = world.getMinecraftServer();
        var view = expectedCatalog == null ? null : ServerStructureReloads.view(server, expectedCatalog);
        var metadata = new ControllerDisplayData(type.id(), orientation(),
            loaded && configuration != null && lifecycle.formed(), displayGeneration, nextSequence);
        MachineRenderSnapshot snapshot = null;
        if (view != null && loaded && configuration != null) {
            snapshot = ControllerRenderSnapshots.capture(original, configuration, view, metadata, pos,
                () -> epoch == attachmentEpoch && isAttached() && machine() == original && host == originalHost &&
                    displaySequence == previousSequence && ServerStructureReloads.view(server, expectedCatalog) == view);
            if (snapshot == null) return;
        } else if (view != null) {
            var ids = new ObjectArrayList<ResourceLocation>();
            MachineAnimationState.Snapshot animation = null;
            if (loaded) {
                original.requirePersistenceBoundary();
                var elements2 = original.components().assemblyBindings();
                for (int index2 = 0; index2 < elements2.size(); index2++) {
                    var binding = elements2.get(index2);
                    ids.add(binding.type().id());
                }
                var state = original.components().get(MachineAnimationState.TYPE);
                if (state != null) animation = state.snapshot();
            }
            snapshot = new MachineRenderSnapshot(metadata, new MachineRenderSnapshot.CatalogToken(view.session(), view.sequence()), pos,
                configuration == null ? null : configuration.definition().id(), List.of(), List.of(), ids, animation);
        }
        // Session publication can briefly be unavailable during reload; metadata conservatively revokes formation.
        if (view == null && metadata.formed())
            metadata = new ControllerDisplayData(metadata.type(), metadata.orientation(), false, metadata.generation(), metadata.sequence());
        var ordinary = dataSnapshots.observe(loaded ? original : null, metadata.generation());
        boolean dataChanged = ordinary != serverDataSnapshot;
        var bindings = loaded ? original.components().assemblyBindings() : List.<ComponentMap.SavedBinding<MachineInstance, ?>>of();
        var animationState = loaded ? original.components().get(MachineAnimationState.TYPE) : null;
        if (epoch != attachmentEpoch || !isAttached() || machine() != original || displaySequence != previousSequence)
            return;
        renderMachine = original;
        renderConfiguration = configuration;
        renderMatch = loaded ? lifecycle.structureMatch() : null;
        renderAnimation = animationState == null ? null : animationState.snapshot();
        renderBindings = bindings;
        renderCatalog = view;
        markDirty();
        if (serverRender != null && snapshot != null && ControllerRenderSnapshots.sameContents(serverRender, snapshot)) {
            if (dataChanged) publishData(ordinary, metadata);
            return;
        }
        var parts = snapshot == null ? List.<ControllerRenderChunks.Part>of() : ControllerRenderChunks.split(snapshot);
        var ordinaryParts = dataChanged ? ControllerRenderChunks.split(ordinary, metadata, dataSession) : dataParts;
        displaySequence = nextSequence;
        serverDisplay = metadata;
        serverRender = snapshot;
        renderParts = parts;
        serverDataSnapshot = ordinary;
        dataParts = ordinaryParts;
        if (dataChanged) serverDataDisplay = metadata;
        var state = world.getBlockState(pos);
        world.notifyBlockUpdate(pos, state, state, 3);
        ControllerRenderSync.remaining(this, parts);
        if (dataChanged) ControllerRenderSync.remainingData(this, ordinaryParts);
    }

    private void publishData(MachineDataSnapshot ordinary, ControllerDisplayData metadata) {
        var parts = ControllerRenderChunks.split(ordinary, metadata, dataSession);
        displaySequence = metadata.sequence();
        serverDataSnapshot = ordinary;
        dataParts = parts;
        serverDataDisplay = metadata;
        ControllerRenderSync.dataOnly(this, parts);
    }

    @SuppressWarnings("DataFlowIssue")
    private void observeRenderState() {
        refreshControllerInventorySlots();
        var current = machine();
        if (current == null) return;
        var lifecycle = current.lifecycle();
        if (lifecycle.state() != MachineLifecycle.State.LOADED || lifecycle.retired()) return;
        if (displayGeneration == 0) displayGeneration = ControllerDisplayData.newGeneration();
        var ordinary = dataSnapshots.observe(current, displayGeneration);
        var configuration = host == null ? null : host.structureConfiguration();
        var animation = current.components().get(MachineAnimationState.TYPE);
        var state = animation == null ? null : animation.snapshot();
        var bindings = current.components().assemblyBindings();
        var catalog = configuration == null ? MachineTypeRegistry.INSTANCE.structureCatalog() : configuration.catalog();
        var view = catalog == null ? null : ServerStructureReloads.view(world.getMinecraftServer(), catalog);
        if (serverDisplay == null || current != renderMachine || configuration != renderConfiguration ||
            lifecycle.structureMatch() != renderMatch || state != renderAnimation || bindings != renderBindings || view != renderCatalog) {
            changed();
        } else if (ordinary != serverDataSnapshot) {
            if (serverRender == null) {
                changed();
                return;
            }
            markDirty();
            publishData(ordinary, new ControllerDisplayData(serverDisplay.type(), serverDisplay.orientation(), serverDisplay.formed(),
                displayGeneration, Math.incrementExact(displaySequence)));
        }
    }

    /**
     * Initial chunk reads use construction data only, never traverse an active machine.
     */
    @SuppressWarnings("DataFlowIssue")
    private void freezeColdDisplay() {
        if (serverDisplay != null) return;
        if (displayGeneration == 0) displayGeneration = ControllerDisplayData.newGeneration();
        serverDisplay = new ControllerDisplayData(type.id(), orientation(), false, displayGeneration, displaySequence);
        // Never traverse a running machine from chunk serialization; the joined observer replaces this cold fact.
        serverDataSnapshot = dataSnapshots.observe(null, displayGeneration);
        serverDataDisplay = serverDisplay;
        dataParts = ControllerRenderChunks.split(serverDataSnapshot, serverDisplay, dataSession);
        var view = ServerStructureReloads.view(world.getMinecraftServer(), MachineTypeRegistry.INSTANCE.structureCatalog());
        if (view != null) {
            serverRender = new MachineRenderSnapshot(serverDisplay, new MachineRenderSnapshot.CatalogToken(view.session(), view.sequence()),
                pos, null, List.of(), List.of(), List.of(), null);
            renderParts = ControllerRenderChunks.split(serverRender);
        }
    }

    public List<ControllerRenderChunks.Part> serverRenderParts() {
        requireServer();
        freezeColdDisplay();
        return renderParts;
    }

    public List<ControllerRenderChunks.Part> serverDataParts() {
        requireServer();
        freezeColdDisplay();
        return dataParts;
    }

    public @Nullable ControllerDisplayData serverDataDisplay() {
        requireServer();
        freezeColdDisplay();
        return serverDataDisplay;
    }

    /**
     * Exact watch replay holds the joined server owner; serialization never advances this clock.
     */
    @SuppressWarnings("DataFlowIssue")
    public @Nullable ControllerDisplayData refreshDataReplayAtBoundary() {
        requireServer();
        scheduler().requireOwnerBoundary();
        if (!isAttached() || dataParts.isEmpty() || serverDataDisplay == null) return null;
        var current = serverDisplay;
        long next = Math.incrementExact(displaySequence);
        displaySequence = next;
        // A watch-local replay must not replace the canonical header seen by all other viewers.
        return new ControllerDisplayData(current.type(), current.orientation(), current.formed(), current.generation(), next);
    }

    /**
     * Complete ordinary data only; a partial successor, unloaded tile or former connection revokes it.
     */
    @SuppressWarnings("unused") // Public read-only data entry for native consumers and addons.
    public @Nullable MachineDataSnapshot dataSnapshot() {
        var header = dataAssembler.header();
        if (world == null || !world.isRemote || !isAttached() ||
            clientDataConnection != PrototypeEngineering.proxy.controllerDataConnection(this, null) ||
            clientDataDisplay == null || header == null || !dataAssembler.current(clientDataDisplay, header.catalog()))
            return null;
        return clientDataSnapshot;
    }

    /**
     * Only a complete current client view is visible to later renderer consumers.
     */
    @SuppressWarnings("unused") // Public read-only entry for the following renderer migration stage and addons.
    public @Nullable MachineRenderSnapshot renderSnapshot() {
        if (world == null || !world.isRemote) return null;
        return PrototypeEngineering.proxy.currentControllerRender(this);
    }

    @Override
    @SuppressWarnings("DataFlowIssue")
    public @NotNull NBTTagCompound getUpdateTag() {
        requireServer();
        freezeColdDisplay();
        if (!renderParts.isEmpty()) {
            var tag = ControllerRenderSync.tag(this, renderParts.getFirst());
            if (!dataParts.isEmpty())
                tag.setTag("Data", ControllerRenderSync.dataTag(dataParts.getFirst(), serverDataDisplay));
            return tag;
        }
        var tag = new NBTTagCompound();
        tag.setInteger("x", pos.getX());
        tag.setInteger("y", pos.getY());
        tag.setInteger("z", pos.getZ());
        tag.setTag("Display", serverDisplay.encode());
        if (!dataParts.isEmpty())
            tag.setTag("Data", ControllerRenderSync.dataTag(dataParts.getFirst(), serverDataDisplay));
        return tag;
    }

    @Override
    public SPacketUpdateTileEntity getUpdatePacket() {
        return new SPacketUpdateTileEntity(pos, 0, getUpdateTag());
    }

    @Override
    public void handleUpdateTag(@NotNull NBTTagCompound tag) {
        acceptClientTag(tag, null);
    }

    private void acceptClientTag(NBTTagCompound tag, @Nullable NetworkManager manager) {
        if (world == null || !world.isRemote) throw new IllegalStateException("Display data requires the client world");
        if (!isAttached() || !PrototypeEngineering.proxy.controllerDisplayConnectionCurrent(this, manager)) return;
        if (tag.getInteger("x") != pos.getX() || tag.getInteger("y") != pos.getY() || tag.getInteger("z") != pos.getZ())
            return;
        var payload = tag.getCompoundTag("Display");
        if (!type.id().equals(new ResourceLocation(payload.getString("Type")))) return;
        var incoming = ControllerDisplayData.decode(payload);
        observeClientDataGeneration(incoming.generation());
        if (tag.hasKey("Data")) {
            var ordinary = tag.getCompoundTag("Data");
            var metadata = ControllerDisplayData.decode(ordinary.getCompoundTag("Display"));
            if (type.id().equals(metadata.type())) {
                observeClientDataGeneration(metadata.generation());
                acceptClientData(metadata, ordinary.getCompoundTag("Payload"), manager);
            }
        }
        if (tag.hasKey("DataOnly") && tag.getBoolean("DataOnly")) return;
        // Includes the same-tile unload/reload ABA case: an old complete Display cannot seed a fresh assembler.
        if (!incoming.follows(display)) return;
        if (tag.hasKey("Render")) {
            var part = ControllerRenderChunks.Part.decode(incoming, tag.getCompoundTag("Render"));
            PrototypeEngineering.proxy.receiveControllerRender(this, manager, part, this::installClientRender);
        } else if (!incoming.formed() && incoming.follows(display)) {
            PrototypeEngineering.proxy.receiveControllerDisplay(this, manager, incoming, this::installClientRender);
            installClientDisplay(incoming);
        }
    }

    private void installClientRender(MachineRenderSnapshot snapshot) {
        if (!isAttached() || !snapshot.controller().equals(pos) || !snapshot.display().follows(display)) return;
        installClientDisplay(snapshot.display());
    }

    private void resetClientData() {
        var pending = dataAssembler.header();
        if (pending != null && pending.display().follows(clientDataDisplay)) clientDataDisplay = pending.display();
        dataAssembler.retire();
        dataAssembler = new ControllerRenderChunks.Assembler();
        if (clientDataGeneration > 0) dataAssembler.observeGeneration(clientDataGeneration);
        if (clientDataDisplay != null) dataAssembler.withdraw(clientDataDisplay);
        clientDataSnapshot = null;
        clientDataConnection = null;
    }

    private void observeClientDataGeneration(long generation) {
        // Data revisions belong to one server TE generation, unlike watch-local transport sequences.
        if (generation > clientDataGeneration) clientDataRevision = 0;
        clientDataGeneration = Math.max(clientDataGeneration, generation);
        dataAssembler.observeGeneration(clientDataGeneration);
        if (clientDataSnapshot != null && clientDataSnapshot.generation() < clientDataGeneration)
            clientDataSnapshot = null;
    }

    private void acceptClientData(ControllerDisplayData incoming, NBTTagCompound tag, @Nullable NetworkManager manager) {
        var connection = PrototypeEngineering.proxy.controllerDataConnection(this, manager);
        if (connection == null || incoming.generation() < clientDataGeneration ||
            clientDataDisplay != null && !incoming.follows(clientDataDisplay) && !incoming.equals(clientDataDisplay))
            return;
        if (clientDataConnection != null && clientDataConnection != connection) resetClientData();
        clientDataConnection = connection;
        var part = ControllerRenderChunks.Part.decode(incoming, tag);
        if (part.catalog().sequence() != 0)
            throw new IllegalArgumentException("Invalid controller data transport token");
        try {
            var complete = dataAssembler.receiveData(part);
            if (complete != null) {
                if (clientDataDisplay != null && complete.generation() == clientDataDisplay.generation() && complete.revision() < clientDataRevision)
                    throw new IllegalArgumentException("Controller data revision moved backwards");
                clientDataDisplay = incoming;
                clientDataRevision = complete.revision();
                clientDataSnapshot = complete;
            }
        } finally {
            var header = dataAssembler.header();
            if (clientDataDisplay == null || header == null || !dataAssembler.current(clientDataDisplay, header.catalog()))
                clientDataSnapshot = null;
        }
    }

    private void installClientDisplay(ControllerDisplayData incoming) {
        display = incoming;
        orientation = incoming.orientation();
        world.markBlockRangeForRenderUpdate(pos, pos);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void onDataPacket(@NotNull NetworkManager manager, @NotNull SPacketUpdateTileEntity packet) {
        if (packet.getPos().equals(pos) && packet.getTileEntityType() == 0)
            acceptClientTag(packet.getNbtCompound(), manager);
    }

    private boolean isAttached() {
        return world != null && !isInvalid() && world.isBlockLoaded(pos, false);
    }

    private MachineControllerBlockHost requireBlock() {
        if (!(world.getBlockState(pos).getBlock() instanceof MachineControllerBlockHost block)) {
            throw new IllegalStateException("Controller tile has no controller block");
        }
        return block;
    }

    @SuppressWarnings("DataFlowIssue")
    private void requireServer() {
        if (world == null || world.isRemote || !world.getMinecraftServer().isCallingFromMinecraftThread()) {
            throw new IllegalStateException("Controller operation requires its attached server thread");
        }
    }

    private TaskScheduler scheduler() {
        requireServer();
        return ServerTaskSchedulers.forServer(world.getMinecraftServer());
    }

    private record Placement(World world, BlockPos position, MachineType type, UUID player) {
    }
}
