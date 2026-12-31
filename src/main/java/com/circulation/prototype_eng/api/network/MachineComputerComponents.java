package com.circulation.prototype_eng.api.network;

import com.circulation.prototype_eng.api.component.ComponentType;
import com.circulation.prototype_eng.api.machine.MachineInstance;
import com.circulation.prototype_eng.api.machine.component.MachineHatches;
import com.circulation.prototype_eng.api.machine.identity.MachineIdentityRegistry;
import com.circulation.prototype_eng.api.machine.lifecycle.MachineLifecycleEvent;
import com.circulation.prototype_eng.api.machine.lifecycle.MachineLifecycleListener;
import com.circulation.prototype_eng.api.network.resource.ComputationHatch;
import com.circulation.prototype_eng.api.network.resource.NetworkComputerComponentInventory;
import com.circulation.prototype_eng.api.network.resource.NetworkComputerComponentRegistry;
import com.circulation.prototype_eng.api.network.resource.NetworkResourceModifier;
import com.circulation.prototype_eng.api.network.resource.NetworkResourceType;
import com.circulation.prototype_eng.api.storage.SlottedResourceStorage;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.Reference2DoubleMap;
import it.unimi.dsi.fastutil.objects.Reference2DoubleOpenHashMap;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

/** Keep this component attached during a loaded generation. Unload before replacing or removing it. */
@SuppressWarnings("DataFlowIssue")
public final class MachineComputerComponents implements MachineLifecycleListener {
    private static final VarHandle SUPPLY_REVISION;

    static {
        try {
            SUPPLY_REVISION = MethodHandles.lookup().findVarHandle(MachineComputerComponents.class, "supplyRevision", long.class);
        } catch (ReflectiveOperationException failure) {
            throw new ExceptionInInitializerError(failure);
        }
    }

    private final MachineInstance owner;
    private final NetworkComputerComponentRegistry registry;
    @Nullable
    private final Function<MachineInstance, Sources> source;
    private final ObjectArrayList<ComputationHatch> observed = new ObjectArrayList<>();
    private final Runnable changed = this::invalidateSupply;
    @SuppressWarnings("unused") // Accessed through SUPPLY_REVISION.
    private long supplyRevision;
    private MachineHatches bindings;
    private volatile @Nullable CapturedComposition cached;

    private MachineComputerComponents(MachineInstance owner,
                                      NetworkComputerComponentRegistry registry,
                                      @Nullable Function<MachineInstance, Sources> source) {
        this.owner = owner;
        this.registry = registry;
        this.source = source;
    }

    /**
     * Compares component identity, quantity and supply; material balances and reservations do not change composition.
     */
    public static boolean sameComposition(NetworkComputerComponentInventory before, NetworkComputerComponentInventory after) {
        var old = before.components();
        var next = after.components();
        if (old.size() != next.size()) return false;
        for (int i = 0; i < old.size(); i++) {
            var a = old.get(i);
            var b = next.get(i);
            if (!a.item().equals(b.item()) || a.count() != b.count()
                || !a.definition().resourcesPerItem().equals(b.definition().resourcesPerItem())
                || !a.definition().requiredResources().equals(b.definition().requiredResources())
                || a.definition().energyPerTick() != b.definition().energyPerTick()
                || a.definition().concurrencyPerItem() != b.definition().concurrencyPerItem()) return false;
        }
        return true;
    }

    public static ComponentType<MachineInstance, MachineComputerComponents> component(ResourceLocation id, NetworkComputerComponentRegistry registry) {
        return new ComponentType<>(id, owner -> new MachineComputerComponents(owner, registry, null), List.of());
    }

    /**
     * Special hosts supply stable views of their physical slots, sharing the underlying StorageContext across aliases.
     */
    @SuppressWarnings("unused") // Public external warehouse source.
    public static ComponentType<MachineInstance, MachineComputerComponents> component(ResourceLocation id, NetworkComputerComponentRegistry registry,
                                                                                      Function<MachineInstance, Sources> source) {
        return new ComponentType<>(id, owner -> new MachineComputerComponents(owner, registry, source), List.of());
    }

    public long compositionVersion() {
        var captured = cached;
        return captured == null ? 0 : captured.version();
    }

    /**
     * Safe for permission proofs; resource input holds do not change installed item composition.
     */
    public boolean compositionCurrent(long version) {
        var captured = cached;
        return captured != null && version == captured.version() && current(captured);
    }

    public BooleanSupplier compositionProof(long version) {
        var captured = cached;
        if (source != null && captured != null) {
            // External proofs describe these exact physical slots, even when a replacement supplies identical items.
            if (captured.concurrent()) {
                return (NetworkRuntime.ConcurrentProof) () -> version == captured.version() && current(captured);
            }
            return () -> version == captured.version() && current(captured);
        }
        if (captured != null && captured.concurrent()) {
            return (NetworkRuntime.ConcurrentProof) () -> concurrentCompositionCurrent(version);
        }
        return () -> compositionCurrent(version);
    }

    private boolean concurrentCompositionCurrent(long version) {
        var captured = cached;
        return captured != null && version == captured.version() && captured.concurrent() && current(captured);
    }

    private boolean current(CapturedComposition captured) {
        if (captured.revision() != supplyRevision() || cached != captured || !captured.bindingProof().getAsBoolean()) return false;
        boolean valid = source == null ? captured.inventory().providersCurrent() : captured.inventory().current();
        return valid && captured.revision() == supplyRevision() && cached == captured;
    }

    /** Requires exclusive access to this machine's bindings. Never reads a provider without a concurrent proof. */
    @Nullable
    public NetworkComputerComponentInventory installedConcurrent() {
        var captured = cached;
        return captured != null && captured.concurrent() && (source != null || captured.bindings() == MachineHatches.get(owner))
            && current(captured) ? captured.inventory() : null;
    }

    /**
     * An item implementation may signal a changed definition at the same owner boundary as its state change.
     */
    public void invalidateSupply() {
        SUPPLY_REVISION.getAndAdd(this, 1L);
    }

    private long supplyRevision() {
        return (long) SUPPLY_REVISION.getVolatile(this);
    }

    public NetworkComputerComponentInventory installed() {
        requireThread();
        var next = source == null ? MachineHatches.get(owner) : null;
        if (next != null && bindings != next) {
            unbind();
            var seen = new ReferenceOpenHashSet<ComputationHatch>();
            var elements = next.resources();
            for (int index1 = 0; index1 < elements.size(); index1++) {
                var hatch = elements.get(index1);
                if (hatch instanceof ComputationHatch computation && seen.add(computation)) {
                    observed.add(computation);
                    computation.addListener(changed);
                }
            }
            bindings = next;
        }
        var previous = cached;
        if (previous != null && current(previous)) return previous.inventory();
        long revision = supplyRevision();
        NetworkComputerComponentInventory captured;
        BooleanSupplier bindingProof;
        if (source == null) {
            var storages = new ObjectArrayList<SlottedResourceStorage>(observed.size());
            for (int index2 = 0; index2 < observed.size(); index2++) {
                var hatch = observed.get(index2);
                storages.add(hatch.inventory());
            }
            captured = NetworkComputerComponentInventory.capture(registry, owner, storages);
            bindingProof = hatchProof();
        } else {
            var sources = source.apply(owner);
            captured = NetworkComputerComponentInventory.capture(registry, owner, sources.storages());
            bindingProof = sources.current();
        }
        long version = previous == null ? 1 : previous.version();
        if (previous != null && !sameComposition(previous.inventory(), captured)) version++;
        cached = new CapturedComposition(revision, version, captured, next, bindingProof);
        return captured;
    }

    private BooleanSupplier hatchProof() {
        if (observed.isEmpty()) return NetworkRuntime.ConcurrentProof.FIXED;
        var hatches = observed.toArray(ComputationHatch[]::new);
        for (var hatch : hatches) {
            if (!(hatch instanceof ComputationHatch.Concurrent)) return () -> valid(hatches);
        }
        return (NetworkRuntime.ConcurrentProof) () -> valid(hatches);
    }

    private static boolean valid(ComputationHatch[] hatches) {
        for (var hatch : hatches) if (!hatch.isValid()) return false;
        return true;
    }

    @Override
    public void onFormedChanged(MachineLifecycleEvent.FormedChanged event) {
        installed();
    }

    @Override
    public void onUnloaded(MachineLifecycleEvent.Unloaded event) {
        unbind();
    }

    private void unbind() {
        invalidateSupply();
        for (int index = 0; index < observed.size(); index++) {
            var hatch = observed.get(index);
            hatch.removeListener(changed);
        }
        observed.clear();
        bindings = null;
    }

    /**
     * Pair with MachineNetworkDevice.capturedComponent; numeric supply and logical lease capacity both come from items.
     */
    public NetworkRuntime.Capture networkCapture(MachineIdentityRegistry.Registration identity, int level, boolean formed,
                                                 Reference2DoubleMap<NetworkResourceType> declared, NetworkResourceModifier modifier) {
        var installed = installed();
        var current = compositionProof(compositionVersion());
        var combined = new Reference2DoubleOpenHashMap<>(declared);
        for (var entry : installed.resourcesPerTick().reference2DoubleEntrySet()) {
            double amount = entry.getDoubleValue();
            NetworkResourceModifier.sum(amount, combined.getDouble(entry.getKey()));
            combined.addTo(entry.getKey(), amount);
        }
        var snapshot = new NetworkDeviceSnapshot(identity.identity(), NetworkDeviceRole.COMPUTER, level, formed,
            identity.loadOrder(), installed.concurrencyPerTick(), combined, modifier, 0, 0);
        var lifecycle = owner.lifecycle();
        if (current instanceof NetworkRuntime.ConcurrentProof proof) {
            return new NetworkRuntime.Capture(snapshot, (NetworkRuntime.ConcurrentProof) () ->
                lifecycle.schedulingAllowed() && lifecycle.formed() == formed && proof.getAsBoolean());
        }
        return new NetworkRuntime.Capture(snapshot, () -> {
            requireThread();
            return lifecycle.schedulingAllowed() && lifecycle.formed() == formed && current.getAsBoolean();
        });
    }

    private void requireThread() {
        owner.lifecycle().host().requireServerThread();
    }

    private record CapturedComposition(long revision, long version, NetworkComputerComponentInventory inventory,
                                       @Nullable MachineHatches bindings, BooleanSupplier bindingProof) {
        boolean concurrent() {
            return bindingProof instanceof NetworkRuntime.ConcurrentProof && inventory.concurrentProviders();
        }
    }

    /**
     * Exact external source bindings with a read-only proof that acquires no additional storage/domain locks.
     * The supplied list is borrowed and must remain unchanged for the lifetime of this capture.
     */
    public record Sources(List<? extends SlottedResourceStorage> storages, BooleanSupplier current) {
    }
}
