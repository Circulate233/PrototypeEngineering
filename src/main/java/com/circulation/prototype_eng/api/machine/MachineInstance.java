package com.circulation.prototype_eng.api.machine;

import ae2.helpers.externalstorage.GenericStackInv;
import com.circulation.prototype_eng.ControllerConfig;
import com.circulation.prototype_eng.api.component.ComponentMap;
import com.circulation.prototype_eng.api.machine.attribute.MachineAttributes;
import com.circulation.prototype_eng.api.machine.component.AffinityKeyProvider;
import com.circulation.prototype_eng.api.machine.component.MachineHatches;
import com.circulation.prototype_eng.api.machine.component.MachineScheduling;
import com.circulation.prototype_eng.api.machine.lifecycle.MachineLifecycle;
import com.circulation.prototype_eng.api.machine.workslot.MachineWorkSlots;
import com.circulation.prototype_eng.api.machine.workslot.WorkSlotDefinition;
import com.circulation.prototype_eng.api.network.MachineNetworkDevice;
import com.circulation.prototype_eng.api.network.NetworkDeviceEvent;
import com.circulation.prototype_eng.api.recipe.RecipePool;
import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;
import com.circulation.prototype_eng.api.recipe.scanning.RecipeCatalog;
import com.circulation.prototype_eng.api.recipe.scanning.RecipeScanner;
import com.circulation.prototype_eng.api.scheduler.ControllerExecutionPolicy;
import com.circulation.prototype_eng.api.scheduler.ExecutionMode;
import com.circulation.prototype_eng.api.scheduler.planned.PlannedMachineTask;
import com.circulation.prototype_eng.api.structure.StructureComponents;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectLinkedOpenHashSet;
import it.unimi.dsi.fastutil.objects.ObjectLists;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;

/**
 * Published collections are read-only by contract; consumers must not modify them.
 * Per-machine component execution state. The scheduler must give this instance exclusive execution
 * ownership; it may transfer that ownership between threads at a join boundary. A world host attaches
 * one MachineLifecycle before scheduling. Unbound instances support standalone library execution;
 * they carry no world/scheduler permission. Scheduler registration and world matching remain external.
 */
public class MachineInstance implements PlannedMachineTask {
    private static final VarHandle RECIPE_SCAN_REVISION;

    static {
        try {
            RECIPE_SCAN_REVISION = MethodHandles.lookup().findVarHandle(MachineInstance.class, "recipeScanRevision", long.class);
        } catch (ReflectiveOperationException failure) {
            throw new ExceptionInInitializerError(failure);
        }
    }

    private final ReferenceOpenHashSet<MachineWorkSlots> recipeHosts =
        new ReferenceOpenHashSet<>(1);
    private final ReferenceOpenHashSet<RecipeScanner> recipeScanners =
        new ReferenceOpenHashSet<>(1);
    private final ReferenceOpenHashSet<RecipeProcess> recipeOccupants =
        new ReferenceOpenHashSet<>(1);
    private final Object2IntOpenHashMap<ResourceLocation> recipeThreadCounts =
        new Object2IntOpenHashMap<>(1);
    private final ComponentMap<MachineInstance> components = new ComponentMap<>();
    private final MachineAttributes attributes = new MachineAttributes();
    private final MachineTiming timing = new MachineTiming();
    @Nullable
    private final MachineType type;
    private List<MachineWorkSlots> recipeHostView = ObjectLists.emptyList();
    @Nullable
    private List<RecipeScanner> recipeScannerSnapshot;
    private long recipeRosterRevision;
    @SuppressWarnings("unused") // Accessed through RECIPE_SCAN_REVISION.
    private long recipeScanRevision;
    @Nullable
    private MachineLifecycle lifecycle;
    @Nullable
    private ObjectArrayList<BooleanSupplier> recipeWorkGates;
    @Nullable
    private MachineNetworkDevice networkDevice;
    private boolean networkRecipes;
    @Nullable
    private ControllerEnergy controllerEnergy;
    /**
     * Standalone execution has no declared machine type or world authority.
     */
    public MachineInstance() {
        type = null;
    }

    /**
     * Retains the canonical declaration only. The controller must attach its host before creating
     * declared components; construction never invokes factories or reads an unattached world.
     */
    public MachineInstance(@NotNull MachineType type) {
        this.type = type;
    }

    public MachineTiming timing() {
        return timing;
    }

    /**
     * Whether the physical controller registers this runtime for business ticks. Fixed for the loaded
     * generation; passive runtimes still receive lifecycle events and independent structure checks.
     */
    public boolean requiresTick() {
        return true;
    }

    /**
     * Explicit type override, then explicit role attachment, then the server's ordinary default.
     */
    public boolean requiresNetwork() {
        int required = type == null ? -1 : type.networkRequirement();
        if (required != -1) return required == 1;
        return networkDevice != null && !networkDevice.automatic() || type != null && ControllerConfig.defaultRequiresNetwork();
    }

    /**
     * Called by the role component during assembly; the binding stays fixed for the loaded generation.
     */
    public void bindNetworkDevice(MachineNetworkDevice device) {
        networkDevice = device;
    }

    public @Nullable MachineNetworkDevice networkDevice() {
        return networkDevice;
    }

    public void onNetworkEvent(NetworkDeviceEvent event) {
        if (type != null) {
            var elements = type.networkEvents();
            for (int index1 = 0; index1 < elements.size(); index1++) {
                var callback = elements.get(index1);
                callback.accept(event);
            }
        }
    }

    public long networkEnergy(long amount) {
        return networkDevice == null ? amount : networkDevice.energyCost(amount);
    }

    /**
     * Default controller upkeep is free. Nonnegative values are fixed for this loaded generation.
     */
    public long energyPerTick() {
        return 0;
    }

    public boolean canPayPower(long tick) {
        if (energyPerTick() == 0) return true;
        if (controllerEnergy == null) controllerEnergy = new ControllerEnergy();
        return controllerEnergy.canPay(this, tick);
    }

    /**
     * Owner boundary only; the caller must settle returned tokens and skip the shared FREE result.
     */
    public @Nullable ControllerEnergy.Payment reservePower(long tick) {
        if (energyPerTick() == 0) return ControllerEnergy.Payment.FREE;
        if (controllerEnergy == null) controllerEnergy = new ControllerEnergy();
        return controllerEnergy.reserve(this, tick);
    }

    /**
     * All logical hosts share this machine's allowance, including explicitly constructed external hosts.
     */
    public void registerRecipeHost(MachineWorkSlots host) {
        if (host.owner() != this) throw new IllegalArgumentException("Foreign recipe host");
        if (!recipeHosts.add(host)) return;
        var hosts = new ObjectArrayList<>(recipeHostView);
        hosts.add(host);
        recipeHostView = hosts;
        recipeRosterRevision = Math.incrementExact(recipeRosterRevision);
    }

    /**
     * Immutable registration snapshot; only registering a new host publishes a replacement.
     */
    public List<MachineWorkSlots> recipeHosts() {
        return recipeHostView;
    }

    /**
     * Layout replacements also revoke retained vacancy observations, including empty dynamic layouts.
     */
    public final void recordRecipeHostLayoutChange(MachineWorkSlots host) {
        if (!recipeHosts.contains(host)) throw new IllegalArgumentException("Unregistered recipe host");
        recipeRosterRevision = Math.incrementExact(recipeRosterRevision);
    }

    public MachineWorkSlots createRecipeHost(List<WorkSlotDefinition> definitions,
                                             Set<ResourceLocation> groups) {
        return new MachineWorkSlots(this, definitions, groups);
    }

    public RecipeScanner createRecipeScanner(MachineWorkSlots host,
                                             RecipeCatalog catalog, LongSupplier seeds) {
        if (host.owner() != this) throw new IllegalArgumentException("Foreign scanner host");
        return new RecipeScanner(host, catalog, seeds);
    }

    public final void registerRecipeScanner(RecipeScanner scanner) {
        if (scanner.host().owner() != this) throw new IllegalArgumentException("Foreign recipe scanner");
        networkRecipes |= scanner.usesNetwork();
        if (recipeScanners.add(scanner)) recipeScannerSnapshot = null;
    }

    public final boolean hasNetworkRecipes() {
        return networkRecipes;
    }

    public final List<RecipeScanner> recipeScanners() {
        if (recipeScannerSnapshot == null)
            recipeScannerSnapshot = new ObjectArrayList<>(recipeScanners);
        return recipeScannerSnapshot;
    }

    public boolean supportsStableFixedInputLowerBounds() {
        return false;
    }

    public final int recipeThreadCount(ResourceLocation recipe) {
        return recipeThreadCounts.getInt(recipe);
    }

    public final long recipeRosterRevision() {
        return recipeRosterRevision;
    }

    /** Queues discovery at the next scheduled opportunity without touching owner-thread state. */
    public final void requestRecipeScan() {
        RECIPE_SCAN_REVISION.getAndAdd(this, 1L);
    }

    public final long recipeScanRevision() {
        return (long) RECIPE_SCAN_REVISION.getVolatile(this);
    }

    /**
     * Same owner publication as attach/detach; reservations and attached processes count once.
     */
    public final void recordRecipeOccupant(RecipeProcess process) {
        if (process.owner() != this) throw new IllegalArgumentException("Foreign recipe occupant");
        if (recipeOccupants.contains(process)) return;
        var id = process.recipe().id();
        if (recipeThreadCounts.getInt(id) == Integer.MAX_VALUE)
            throw new ArithmeticException("Recipe thread count overflow");
        recipeOccupants.add(process);
        recipeThreadCounts.addTo(id, 1);
        recipeRosterRevision = Math.incrementExact(recipeRosterRevision);
    }

    public final void releaseRecipeOccupant(RecipeProcess process) {
        if (!recipeOccupants.remove(process)) return;
        var id = process.recipe().id();
        if (recipeThreadCounts.addTo(id, -1) == 1) recipeThreadCounts.removeInt(id);
        recipeRosterRevision = Math.incrementExact(recipeRosterRevision);
    }

    @Nullable
    public MachineType type() {
        return type;
    }

    /**
     * The single runtime pool-selection override called by the recipe framework. Default declared
     * machines use only their static pool IDs; a standalone instance uses the supplied catalog.
     * Overrides may select any canonical pool from that catalog, including outside the static list.
     * Empty means no automatic candidates. The returned collection must stay immutable while the
     * logical scan pass captures it across budget yields. This cooperative callback runs on the execution owner and
     * must use thread-safe component/state facts, never an unavailable World or team backend.
     * A new pass after admission, exhaustion or an explicit safe reset samples again;
     * selection changes during the pass apply to the next pass. Existing processes and static JEI bindings are unaffected.
     */
    public List<RecipePool> getRecipePools(RecipeCatalog catalog) {
        return type == null ? catalog.pools() : catalog.poolsFor(type);
    }

    /**
     * Host assembly boundary; an attached lifecycle cannot be replaced or shared across machines.
     */
    public void attachLifecycle(MachineLifecycle lifecycle) {
        if (this.lifecycle != null || lifecycle.machine() != this) {
            throw new IllegalStateException("Machine lifecycle is already attached or belongs to another machine");
        }
        this.lifecycle = lifecycle;
    }

    @Nullable
    public MachineLifecycle lifecycle() {
        return lifecycle;
    }

    public boolean canProcessRecipes() {
        if (!(lifecycle == null ? type == null : lifecycle.processingAllowed())) {
            return false;
        }
        return recipeWorkAllowed();
    }

    /**
     * Additional permissions for low-level recipe APIs; formation remains the scheduler host's condition.
     */
    public boolean recipeWorkAllowed() {
        if (requiresNetwork() && (networkDevice == null || !networkDevice.allowsNetworkWork())) return false;
        if (recipeWorkGates != null) {
            for (int index = 0; index < recipeWorkGates.size(); index++) {
                var permission = recipeWorkGates.get(index);
                if (!permission.getAsBoolean()) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * Adds a permanent recipe-only condition during unpublished assembly. Conditions must read only
     * thread-safe runtime state; they may not read a World or team backend on recipe workers.
     * Gates are recreated by component factories, never persisted, removed, or used to retire ordinary components.
     */
    @SuppressWarnings("unused") // Public extension for additional recipe permissions.
    public void addRecipeWorkGate(BooleanSupplier permission) {
        if (lifecycle != null) {
            lifecycle.host().requireServerThread();
            if (lifecycle.state() != MachineLifecycle.State.CREATED) {
                throw new IllegalStateException("Recipe gates require unpublished assembly");
            }
        }
        if (recipeWorkGates == null) {
            recipeWorkGates = new ObjectArrayList<>();
        }
        recipeWorkGates.add(permission);
    }

    @Override
    public MachineInstance plannedMachine() {
        return this;
    }

    /**
     * Unformed machines still run their ordinary non-recipe components.
     */
    @Override
    public boolean active() {
        return lifecycle == null ? type == null : lifecycle.schedulingAllowed();
    }

    @Override
    public ExecutionMode executionMode() {
        if (executionPolicy() != null) return ExecutionMode.PLANNED_PARALLEL;
        var scheduling = components.get(MachineScheduling.TYPE);
        return scheduling != null ? scheduling.mode() : type != null && type.hasExplicitExecutionMode()
            ? type.executionMode() : defaultExecutionMode();
    }

    /**
     * Concrete runtimes select their normal scheduler path; explicit declarations remain authoritative.
     */
    protected ExecutionMode defaultExecutionMode() {
        return ExecutionMode.CONCURRENT;
    }

    /**
     * A restored or explicitly replaced scheduling component is authoritative, including legacy null.
     */
    @Nullable
    public ControllerExecutionPolicy executionPolicy() {
        var scheduling = components.get(MachineScheduling.TYPE);
        if (scheduling != null) return scheduling.policy();
        if (type != null) {
            if (type.executionPolicy() != null) return type.executionPolicy();
            if (type.hasExplicitExecutionMode()) return null;
        }
        return defaultExecutionPolicy();
    }

    /**
     * Ordinary machines retain their execution mode unless a controller policy is explicitly selected.
     */
    @Nullable
    protected ControllerExecutionPolicy defaultExecutionPolicy() {
        return null;
    }

    /**
     * Captured by the scheduler on the owner thread; actual balance aliases share affinity keys.
     */
    @Override
    public Set<?> affinityKeys() {
        var keys = new ObjectLinkedOpenHashSet<>();
        var hatches = MachineHatches.get(this);
        var elements5 = hatches.resources();
        for (int index5 = 0; index5 < elements5.size(); index5++) {
            var hatch = elements5.get(index5);
            var input = hatch.inputStorageIdentity();
            var output = hatch.outputStorageIdentity();
            if (input != null) {
                keys.add(input);
            }
            if (output != null) {
                keys.add(output);
            }
        }
        var elements2 = hatches.energyInputs();
        for (int index2 = 0; index2 < elements2.size(); index2++) {
            var input = elements2.get(index2);
            keys.add(input.storageIdentity());
        }
        var elements3 = hatches.energyOutputs();
        for (int index3 = 0; index3 < elements3.size(); index3++) {
            var output = elements3.get(index3);
            keys.add(output.storageIdentity());
        }
        var elements4 = components.assemblyBindings();
        for (int index4 = 0; index4 < elements4.size(); index4++) {
            var binding = elements4.get(index4);
            if (binding.component() instanceof AffinityKeyProvider provider) {
                keys.addAll(provider.affinityKeys());
            }
        }
        return keys;
    }

    /**
     * Controller resources are owner-thread state; recipe workers must capture required facts first.
     */
    @SuppressWarnings("unused") // Addon components obtain the native controller inventory.
    public GenericStackInv controllerInventory() {
        return lifecycle == null ? ControllerInventory.empty() : lifecycle.host().controllerInventory();
    }

    public void requirePersistenceBoundary() {
        if (type != null && lifecycle == null) {
            throw new IllegalStateException("Declared machine has no attached lifecycle");
        }
        if (lifecycle != null) {
            lifecycle.requirePersistenceBoundary();
        }
    }

    /**
     * Baseline attributes; mutate only while this machine has exclusive execution ownership.
     */
    public MachineAttributes attributes() {
        return attributes;
    }

    public ComponentMap<MachineInstance> components() {
        return components;
    }

    /**
     * Structure-derived ports are replaced together at each joined refresh and are never persisted.
     */
    public StructureComponents structureComponents() {
        var ports = components.get(StructureComponents.TYPE);
        return ports == null ? StructureComponents.EMPTY : ports;
    }

    /**
     * Runs all pre callbacks, all normal callbacks, then all post callbacks. Never swallows errors.
     */
    @Override
    public void onSchedule() {
        if (lifecycle == null) {
            if (type != null) {
                throw new IllegalStateException("Declared machine has no attached lifecycle");
            }
            components.tick(this);
        } else {
            lifecycle.runScheduled(() -> components.tick(this));
        }
    }
}
