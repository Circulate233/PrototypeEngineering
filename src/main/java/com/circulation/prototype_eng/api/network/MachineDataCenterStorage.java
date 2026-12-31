package com.circulation.prototype_eng.api.network;

import com.circulation.prototype_eng.api.component.ComponentType;
import com.circulation.prototype_eng.api.machine.MachineInstance;
import com.circulation.prototype_eng.api.machine.identity.MachineIdentityRegistry;
import com.circulation.prototype_eng.api.machine.identity.MachineOwnership;
import com.circulation.prototype_eng.api.machine.lifecycle.MachineLifecycleEvent;
import com.circulation.prototype_eng.api.machine.lifecycle.MachineLifecycleListener;
import com.circulation.prototype_eng.api.machine.persistence.MachineComponentCodec;
import com.circulation.prototype_eng.api.network.resource.NetworkResourceModifier;
import com.circulation.prototype_eng.api.network.resource.NetworkResourceType;
import com.circulation.prototype_eng.api.research.DataCenterResearchSnapshot;
import com.circulation.prototype_eng.api.research.ResearchRegistry;
import com.circulation.prototype_eng.api.research.TeamResearchView;
import com.circulation.prototype_eng.api.research.disk.ResearchDiskCommit;
import com.circulation.prototype_eng.api.research.disk.ResearchDiskStorage;
import com.circulation.prototype_eng.api.research.download.DataCenterTransferInventory;
import com.circulation.prototype_eng.research.DataCenterStorageNbt;
import com.circulation.prototype_eng.research.ResearchDataCenter;
import com.circulation.prototype_eng.research.disk.MinecraftDataCenterPersistence;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Reference2DoubleMap;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Persistent physical database attachment. Its version proof also requires the exact live component binding.
 * Operations run after onLoaded initializes storage; codecs encode initialized storage and restore fresh attachments.
 */
public final class MachineDataCenterStorage implements ResearchDiskStorage, MachineLifecycleListener {
    public static final MachineComponentCodec<MachineDataCenterStorage> CODEC = new MachineComponentCodec<>() {
        @Override
        public NBTTagCompound encode(MachineInstance owner, MachineDataCenterStorage component) {
            component.requireOwner(owner);
            owner.requirePersistenceBoundary();
            return component.encodeState();
        }

        @Override
        public MachineDataCenterStorage restore(MachineInstance owner, MachineDataCenterStorage component, NBTTagCompound saved) {
            component.requireOwner(owner);
            owner.requirePersistenceBoundary();
            if (component.state != null) {
                throw new IllegalStateException("Data-center restore requires a fresh attachment");
            }
            var savedState = DataCenterStorageNbt.decodeState(saved, component.registry);
            var snapshot = savedState.contents();
            if (snapshot.level() != component.level || snapshot.capacity() != component.capacity) {
                throw new IllegalArgumentException("Saved data-center metadata differs from its declaration");
            }
            component.state = ResearchDataCenter.restore(savedState, component.registry, component::requireThread, component::changed);
            component.transfers.restore(saved.getCompoundTag("Transfers"));
            return component;
        }

        @Override
        public void validate(MachineInstance owner, MachineDataCenterStorage component) {
            component.requireOwner(owner);
        }
    };

    private final MachineInstance owner;
    private final ComponentType<MachineInstance, MachineOwnership> ownershipType;
    private final int level;
    private final int capacity;
    private final ResearchRegistry registry;
    private final Consumer<MachineInstance> dirty;
    private final MachineDataCenterPersistence persistence;
    private final ComponentType<MachineInstance, MachineDataCenterStorage> boundType;
    private final DataCenterTransferInventory transfers;
    @Nullable
    private volatile ResearchDataCenter state;

    private MachineDataCenterStorage(MachineInstance owner, ComponentType<MachineInstance, MachineDataCenterStorage> boundType,
                                     ComponentType<MachineInstance, MachineOwnership> ownership,
                                     int level, int capacity, ResearchRegistry registry, Consumer<MachineInstance> dirty,
                                     MachineDataCenterPersistence persistence) {
        this.owner = owner;
        this.boundType = boundType;
        ownershipType = ownership;
        this.level = level;
        this.capacity = capacity;
        this.registry = registry;
        this.dirty = dirty;
        this.persistence = persistence;
        transfers = new DataCenterTransferInventory(this::requireThread, this::changed, () -> persistCurrent(this::live));
    }

    /**
     * Default native controller storage, using the same exact physical host as its persistence barrier.
     */
    public static ComponentType<MachineInstance, MachineDataCenterStorage> component(ResourceLocation id, int level, int capacity,
                                                                                     ResearchRegistry registry) {
        return component(id, level, capacity, registry, MinecraftDataCenterPersistence::markDirty);
    }

    /**
     * The host supplies its real persistence dirty callback; declare this component before its network role.
     */
    public static ComponentType<MachineInstance, MachineDataCenterStorage> component(ResourceLocation id, int level, int capacity,
                                                                                     ResearchRegistry registry, Consumer<MachineInstance> dirty) {
        return component(id, MachineOwnership.TYPE, level, capacity, registry, dirty);
    }

    public static ComponentType<MachineInstance, MachineDataCenterStorage> component(ResourceLocation id,
                                                                                     ComponentType<MachineInstance, MachineOwnership> ownership, int level, int capacity,
                                                                                     ResearchRegistry registry, Consumer<MachineInstance> dirty) {
        return component(id, ownership, level, capacity, registry, dirty, MinecraftDataCenterPersistence.INSTANCE);
    }

    /**
     * External hosts may supply their real writer and authoritative database readback.
     */
    public static ComponentType<MachineInstance, MachineDataCenterStorage> component(ResourceLocation id, int level, int capacity,
                                                                                     ResearchRegistry registry, Consumer<MachineInstance> dirty,
                                                                                     MachineDataCenterPersistence persistence) {
        return component(id, MachineOwnership.TYPE, level, capacity, registry, dirty, persistence);
    }

    public static ComponentType<MachineInstance, MachineDataCenterStorage> component(ResourceLocation id,
                                                                                     ComponentType<MachineInstance, MachineOwnership> ownership,
                                                                                     int level, int capacity, ResearchRegistry registry,
                                                                                     Consumer<MachineInstance> dirty, MachineDataCenterPersistence persistence) {
        if (level < 0 || capacity < 1) {
            throw new IllegalArgumentException("Invalid physical data-center metadata");
        }
        return new ComponentType<>(id, (owner, type) -> new MachineDataCenterStorage(owner, type, ownership, level, capacity, registry, dirty, persistence),
            List.of(), Set.of(ownership));
    }

    @Override
    @SuppressWarnings("DataFlowIssue")
    public void onLoaded(MachineLifecycleEvent.Loaded event) {
        requireThread();
        var identity = owner.components().get(ownershipType).identity();
        if (state == null) {
            state = new ResearchDataCenter(identity.machineId(), level, capacity, registry, this::requireThread, this::changed);
        } else if (!state.snapshot().dataCenterId().equals(identity.machineId())) {
            throw new IllegalArgumentException("Saved data-center storage has another controller identity");
        }
    }

    @Override
    @SuppressWarnings("DataFlowIssue")
    public DataCenterResearchSnapshot snapshot() {
        requireThread();
        return state.snapshot();
    }

    /**
     * Two physical transfer slots saved with this database component, independent of any open GUI.
     */
    public DataCenterTransferInventory transfers() {
        requireLive();
        return transfers;
    }

    @SuppressWarnings("DataFlowIssue")
    private NBTTagCompound encodeState() {
        var tag = DataCenterStorageNbt.encodeState(state.persistentState());
        tag.setTag("Transfers", transfers.encode());
        return tag;
    }

    @Override
    @SuppressWarnings("DataFlowIssue")
    public boolean current(DataCenterResearchSnapshot snapshot) {
        requireThread();
        return live() && state.current(snapshot);
    }

    @Override
    @SuppressWarnings("DataFlowIssue")
    public Result downloadResearch(ResourceLocation id, int requestedLevel, TeamResearchView cloud, BooleanSupplier current) {
        requireLive();
        return state.downloadResearch(id, requestedLevel, cloud, () -> current.getAsBoolean() && live());
    }

    @Override
    @SuppressWarnings("DataFlowIssue")
    public Result storeFromDisk(Object2IntMap<ResourceLocation> entries, TeamResearchView cloud, BooleanSupplier current) {
        requireLive();
        return state.storeFromDisk(entries, cloud, () -> current.getAsBoolean() && live());
    }

    @Override
    @SuppressWarnings("DataFlowIssue")
    public Result removeResearch(ResourceLocation id, BooleanSupplier current) {
        requireLive();
        return state.removeResearch(id, () -> current.getAsBoolean() && live());
    }

    @Override
    @SuppressWarnings("DataFlowIssue")
    public Result synchronizeLoopingResearch(TeamResearchView cloud, BooleanSupplier current) {
        requireLive();
        return state.synchronizeLoopingResearch(cloud, () -> current.getAsBoolean() && live());
    }


    @Override
    public boolean diskPersistenceAvailable() {
        requireLive();
        return persistence != MinecraftDataCenterPersistence.INSTANCE || MinecraftDataCenterPersistence.available(owner);
    }

    @Override
    @SuppressWarnings("DataFlowIssue")
    public Result commitDisk(ResearchDiskCommit commit, TeamResearchView cloud, BooleanSupplier current) {
        requireLive();
        if (!diskPersistenceAvailable()) throw new IllegalStateException("Data-center disk persistence is unavailable");
        return state.commitDisk(commit, cloud, () -> current.getAsBoolean() && live());
    }

    @Override
    @Nullable
    @SuppressWarnings("DataFlowIssue")
    public ResearchDiskCommit receipt(UUID operationId) {
        requireLive();
        return state.receipt(operationId);
    }

    @Override
    @SuppressWarnings("DataFlowIssue")
    public void persistDisk(ResearchDiskCommit commit, BooleanSupplier physicalCurrent) {
        requireLive();
        if (!commit.equals(state.receipt(commit.operationId())))
            throw new IllegalStateException("Database import receipt is missing or conflicting");
        persistCurrent(physicalCurrent);
    }

    @Override
    @SuppressWarnings("DataFlowIssue")
    public void clearDiskReceipt(ResearchDiskCommit commit, BooleanSupplier physicalCurrent) {
        requireLive();
        state.removeDiskReceipt(commit, () -> physicalCurrent.getAsBoolean() && live());
        persistCurrent(physicalCurrent);
    }

    @SuppressWarnings("DataFlowIssue")
    private void persistCurrent(BooleanSupplier physicalCurrent) {
        requireLive();
        owner.requirePersistenceBoundary();
        if (!diskPersistenceAvailable() || !physicalCurrent.getAsBoolean())
            throw new IllegalStateException("Original database persistence binding is unavailable");
        var backend = state;
        var captured = backend.persistentState();
        var expected = encodeState();
        BooleanSupplier current = () -> physicalCurrent.getAsBoolean() && live() && backend.persistentState() == captured;
        persistence.persistAndVerify(owner, boundType.id(), ownershipType.id(), expected, current);
        requireLive();
        if (!current.getAsBoolean()) throw new IllegalStateException("Database changed during its persistence barrier");
    }

    /**
     * Combine with MachineNetworkDevice.capturedComponent so physical and content proofs are both retained.
     */
    public NetworkRuntime.Capture networkCapture(MachineIdentityRegistry.Registration identity, boolean formed,
                                                 Reference2DoubleMap<NetworkResourceType> resources, NetworkResourceModifier modifier) {
        requireLive();
        var captured = capture();
        var snapshot = new NetworkDeviceSnapshot(identity.identity(), NetworkDeviceRole.DATA_CENTER, level, formed,
            identity.loadOrder(), resources, modifier, capacity, captured.snapshot().storedResearch().size(), captured.snapshot());
        return new NetworkRuntime.Capture(snapshot, publishedProof(captured.snapshot()));
    }

    @SuppressWarnings("DataFlowIssue")
    NetworkRuntime.ConcurrentProof publishedProof(DataCenterResearchSnapshot snapshot) {
        var backend = state;
        return () -> state == backend && backend.current(snapshot) && owner.lifecycle().schedulingAllowed();
    }

    @SuppressWarnings("DataFlowIssue")
    private boolean live() {
        return owner.components().get(boundType) == this
            && owner.lifecycle().schedulingAllowed();
    }

    private void requireLive() {
        requireThread();
        if (!live()) {
            throw new IllegalStateException("Data-center storage attachment is not current");
        }
    }

    @SuppressWarnings("DataFlowIssue")
    private void requireThread() {
        owner.lifecycle().host().requireServerThread();
    }

    private void changed() {
        dirty.accept(owner);
    }

    private void requireOwner(MachineInstance candidate) {
        if (candidate != owner) {
            throw new IllegalArgumentException("Data-center storage belongs to another machine");
        }
    }
}
