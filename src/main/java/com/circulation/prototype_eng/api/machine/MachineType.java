package com.circulation.prototype_eng.api.machine;

import com.circulation.prototype_eng.api.scheduler.CallbackThread;
import com.circulation.prototype_eng.api.machine.event.RecipeExecutionEvent;
import ae2.core.localization.LocalizationEnum;
import com.circulation.prototype_eng.api.component.ComponentMap;
import com.circulation.prototype_eng.api.component.ComponentType;
import com.circulation.prototype_eng.api.machine.event.ControllerInventoryCallback;
import com.circulation.prototype_eng.api.machine.event.ControllerInventoryEvent;
import com.circulation.prototype_eng.api.machine.event.MachineEvent;
import com.circulation.prototype_eng.api.machine.event.MachineEventHandlers;
import com.circulation.prototype_eng.api.machine.event.MachineGuiInfoEvent;
import com.circulation.prototype_eng.api.machine.event.MachineTickEvent;
import com.circulation.prototype_eng.api.machine.persistence.MachineComponentCodec;
import com.circulation.prototype_eng.api.machine.workslot.MachineWorkSlots;
import com.circulation.prototype_eng.api.machine.workslot.WorkSlotDefinition;
import com.circulation.prototype_eng.api.network.ComputerInputWork;
import com.circulation.prototype_eng.api.network.NetworkDeviceEvent;
import com.circulation.prototype_eng.api.network.resource.ComputerInputRecipe;
import com.circulation.prototype_eng.api.recipe.RecipeRegistry;
import com.circulation.prototype_eng.api.recipe.event.RecipeCallback;
import com.circulation.prototype_eng.api.recipe.event.RecipeEvent;
import com.circulation.prototype_eng.api.recipe.scanning.RecipeScanner;
import com.circulation.prototype_eng.api.recipe.scanning.RecipeScanning;
import com.circulation.prototype_eng.api.recipe.scanning.ScanLimits;
import com.circulation.prototype_eng.api.scheduler.ControllerExecutionPolicy;
import com.circulation.prototype_eng.api.scheduler.ExecutionMode;
import it.unimi.dsi.fastutil.objects.Object2DoubleLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2DoubleMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectLinkedOpenHashSet;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.ToIntFunction;

/**
 * Published collections are read-only by contract; consumers must not modify them.
 * Immutable machine declaration shared by registration, assembly and later controller bindings.
 * A structure ID permits declaration before Forge block resolution. Neither this definition nor
 * its resolved structure grants world, owner, scheduler or planned-execution authority.
 * List arguments and results, including nested lists, must support constant-time indexed access.
 */
public final class MachineType {
    private final List<EventHandler<?>> machineEvents;
    private final boolean guiInfoHandlers;
    private final boolean recipeHandlers;
    private final boolean executionHandlers;
    private final List<Consumer<NetworkDeviceEvent>> networkEvents;
    private final List<ComputerInputRecipe> computerInputRecipes;
    private final ResourceLocation id;
    private final String saveRevision;
    private final Function<MachineType, ? extends MachineInstance> instanceFactory;
    private final Map<ComponentType<MachineInstance, ?>, MachineComponentCodec<?>> componentCodecs;
    @Nullable
    private final RecipeRegistry recipeSource;
    @Nullable
    private final ComponentType<MachineInstance, RecipeScanner> recipeScanner;
    private final LocalizationEnum displayName;
    private final LocalizationEnum controllerName;
    private final ResourceLocation structureId;
    private final List<ComponentType<MachineInstance, ?>> componentTypes;
    private final Set<ResourceLocation> recipeGroups;
    private final List<ResourceLocation> recipePoolIds;
    private final List<WorkSlotDefinition> workSlots;
    private final Object2DoubleMap<ResourceLocation> defaultAttributeBases;
    private final ExecutionMode executionMode;
    private final boolean explicitExecutionMode;
    private final int requiresNetwork;
    private final int idleRecipeScanTicks;
    @Nullable
    private final ControllerExecutionPolicy executionPolicy;
    @Nullable
    private final ResourceLocation controllerModel;
    private final int controllerInventorySlots;
    @Nullable
    private final ToIntFunction<MachineInstance> controllerInventorySize;

    private MachineType(Builder builder) {
        machineEvents = List.copyOf(builder.machineEvents);
        guiInfoHandlers = builder.guiInfoHandlers;
        recipeHandlers = builder.recipeHandlers;
        executionHandlers = builder.executionHandlers;
        networkEvents = builder.networkEvents;
        computerInputRecipes = builder.computerInputRecipes;
        id = builder.id;
        saveRevision = builder.saveRevision;
        instanceFactory = builder.instanceFactory;
        componentCodecs = new Object2ObjectLinkedOpenHashMap<>(builder.componentCodecs);
        recipeSource = builder.recipeSource;
        recipeScanner = builder.recipeScanner;
        displayName = builder.displayName;
        controllerName = builder.controllerName;
        structureId = builder.structureId;
        componentTypes = new ObjectArrayList<>(builder.components.values());
        ComponentMap.validateTypes(componentTypes);
        recipePoolIds = new ObjectArrayList<>(builder.recipePools);
        recipeGroups = builder.recipeGroups;
        workSlots = new ObjectArrayList<>(builder.workSlots.values());
        defaultAttributeBases = builder.attributes;
        executionMode = builder.executionMode;
        explicitExecutionMode = builder.explicitExecutionMode;
        requiresNetwork = builder.requiresNetwork;
        idleRecipeScanTicks = builder.idleRecipeScanTicks;
        executionPolicy = builder.executionPolicy == null && !explicitExecutionMode
            && (builder.components.containsKey(MachineWorkSlots.TYPE.id()) || !computerInputRecipes.isEmpty()
            || handles(MachineTickEvent.Pre.class) || handles(MachineTickEvent.Normal.class) || handles(MachineTickEvent.Post.class))
            ? ControllerExecutionPolicy.FULL_ASYNC : builder.executionPolicy;
        controllerModel = builder.controllerModel;
        controllerInventorySlots = builder.controllerInventorySlots;
        controllerInventorySize = builder.controllerInventorySize;
    }

    public static Builder builder(ResourceLocation id, LocalizationEnum displayName, ResourceLocation structureId) {
        return new Builder(id, displayName, structureId);
    }

    public String saveRevision() {
        return saveRevision;
    }

    public MachineInstance createInstance() {
        return instanceFactory.apply(this);
    }

    /**
     * Codec declarations are read-only; a null codec explicitly declares a transient component.
     */
    public Map<ComponentType<MachineInstance, ?>, MachineComponentCodec<?>> componentCodecs() {
        return componentCodecs;
    }

    @Nullable
    public RecipeRegistry recipeSource() {
        return recipeSource;
    }

    @Nullable
    public ComponentType<MachineInstance, RecipeScanner> recipeScanner() {
        return recipeScanner;
    }

    public int idleRecipeScanTicks() {
        return idleRecipeScanTicks;
    }

    private record EventHandler<E extends MachineEvent>(Class<E> type, CallbackThread thread, Consumer<E> handler) {
        private void accept(MachineEvent event) {
            if (type.isInstance(event)) thread.accept(handler, type.cast(event));
        }
    }

    public boolean handles(Class<? extends MachineEvent> event) {
        for (int i = 0; i < machineEvents.size(); i++)
            if (machineEvents.get(i).type().isAssignableFrom(event)) return true;
        return false;
    }

    public boolean hasMachineEvents() {
        return !machineEvents.isEmpty();
    }

    public boolean hasRecipeEvents() {
        return recipeHandlers;
    }

    public boolean hasExecutionEvents() {
        return executionHandlers;
    }

    public boolean hasGuiInfoHandlers() {
        return guiInfoHandlers;
    }

    public void dispatchEvent(MachineEvent event) {
        for (var handler : machineEvents) {
            if (event instanceof RecipeEvent recipe && recipe.propagationStopped()) break;
            handler.accept(event);
        }
    }

    public List<Consumer<NetworkDeviceEvent>> networkEvents() {
        return networkEvents;
    }

    public List<ComputerInputRecipe> computerInputRecipes() {
        return computerInputRecipes;
    }

    /**
     * Pure owner-thread callback; the returned count must fit the default sixteen-slot grid.
     */
    public int controllerInventorySlots(@Nullable MachineInstance machine) {
        return machine == null || controllerInventorySize == null ? controllerInventorySlots
            : ControllerInventory.requireSlotCount(controllerInventorySize.applyAsInt(machine));
    }

    public ResourceLocation id() {
        return id;
    }

    /**
     * Server containers use text(); clients use getLocal() on the same localization contract.
     */
    @SuppressWarnings("unused") // Public display binding for downstream controllers and GUI factories.
    public LocalizationEnum displayName() {
        return displayName;
    }

    public LocalizationEnum controllerName() {
        return controllerName;
    }

    public ResourceLocation structureId() {
        return structureId;
    }

    public List<ComponentType<MachineInstance, ?>> componentTypes() {
        return componentTypes;
    }

    /**
     * Groups for the implicit main slot; empty groups add no filter within the selected pool scope.
     */
    public Set<ResourceLocation> recipeGroups() {
        return recipeGroups;
    }

    /**
     * Static pool references resolved together after all recipe registration; order does not reorder recipes.
     */
    public List<ResourceLocation> recipePoolIds() {
        return recipePoolIds;
    }

    public List<WorkSlotDefinition> workSlots() {
        return workSlots;
    }

    @SuppressWarnings("unused") // Assembly applies these public defaults after restoring persisted attributes.
    public Object2DoubleMap<ResourceLocation> defaultAttributeBases() {
        return defaultAttributeBases;
    }

    public ExecutionMode executionMode() {
        return executionMode;
    }

    /**
     * Explicit declaration overrides the actual runtime controller's default scheduling choice.
     */
    public boolean hasExplicitExecutionMode() {
        return explicitExecutionMode;
    }

    /**
     * Returns -1 for the runtime role/server default, 0 for offline operation, or 1 for required networking.
     */
    public int networkRequirement() {
        return requiresNetwork;
    }

    /**
     * Null retains the existing execution-mode selection and the runtime controller's default.
     */
    @Nullable
    public ControllerExecutionPolicy executionPolicy() {
        return executionPolicy;
    }

    @SuppressWarnings("unused") // Client model registration binds separately without loading client classes here.
    @Nullable
    public ResourceLocation controllerModel() {
        return controllerModel;
    }

    /**
     * Declaration does not execute component factories.
     */
    public static final class Builder {
        private final List<Consumer<NetworkDeviceEvent>> networkEvents = new ObjectArrayList<>();
        private final List<ComputerInputRecipe> computerInputRecipes = new ObjectArrayList<>();

        private final List<EventHandler<?>> machineEvents = new ObjectArrayList<>();
        private boolean guiInfoHandlers, recipeHandlers, executionHandlers;
        private final ResourceLocation id;
        private final Map<ComponentType<MachineInstance, ?>, MachineComponentCodec<?>> componentCodecs = new Object2ObjectLinkedOpenHashMap<>();
        private final LocalizationEnum displayName;
        private LocalizationEnum controllerName;
        private final ResourceLocation structureId;
        private final Object2ObjectLinkedOpenHashMap<ResourceLocation, ComponentType<MachineInstance, ?>> components = new Object2ObjectLinkedOpenHashMap<>();
        private final ObjectLinkedOpenHashSet<ResourceLocation> recipePools = new ObjectLinkedOpenHashSet<>();
        private final ObjectLinkedOpenHashSet<ResourceLocation> recipeGroups = new ObjectLinkedOpenHashSet<>();
        private final Object2ObjectLinkedOpenHashMap<String, WorkSlotDefinition> workSlots = new Object2ObjectLinkedOpenHashMap<>();
        private final Object2DoubleLinkedOpenHashMap<ResourceLocation> attributes = new Object2DoubleLinkedOpenHashMap<>();
        private String saveRevision = "1";
        private Function<MachineType, ? extends MachineInstance> instanceFactory = MachineInstance::new;
        private boolean explicitInstanceFactory;
        @Nullable
        private RecipeRegistry recipeSource;
        @Nullable
        private ComponentType<MachineInstance, RecipeScanner> recipeScanner;
        private ExecutionMode executionMode = ExecutionMode.CONCURRENT;
        private boolean explicitExecutionMode;
        private int requiresNetwork = -1;
        private int idleRecipeScanTicks = RecipeScanner.DEFAULT_IDLE_SCAN_TICKS;
        @Nullable
        private ControllerExecutionPolicy executionPolicy;
        @Nullable
        private ResourceLocation controllerModel;
        private int controllerInventorySlots;
        @Nullable
        private ToIntFunction<MachineInstance> controllerInventorySize;

        public Builder controllerName(LocalizationEnum name) {
            controllerName = Objects.requireNonNull(name);
            return this;
        }

        public Builder controllerName(String translationKey) {
            return controllerName(() -> translationKey);
        }

        private Builder(ResourceLocation id, LocalizationEnum displayName, ResourceLocation structureId) {
            this.id = id;
            this.displayName = displayName;
            controllerName = displayName;
            this.structureId = structureId;
        }

        @SuppressWarnings("UnusedReturnValue")
        public <E extends RecipeEvent> Builder onEvent(
            Class<E> type, RecipeCallback<E> callback) {
            return onEvent(type, CallbackThread.ASYNC, callback);
        }

        @SuppressWarnings("UnusedReturnValue")
        public <E extends RecipeEvent> Builder onEvent(Class<E> type, CallbackThread thread, RecipeCallback<E> callback) {
            Objects.requireNonNull(callback);
            return onEvent(type, thread, (Consumer<E>) event -> event.acceptResult(callback.handle(event)));
        }

        @SuppressWarnings("UnusedReturnValue")
        public <E extends MachineEvent> Builder onEvent(Class<E> eventType, Consumer<E> handler) {
            return onEvent(eventType, CallbackThread.ASYNC, handler);
        }

        @SuppressWarnings("UnusedReturnValue")
        public <E extends MachineEvent> Builder onEvent(Class<E> eventType, CallbackThread thread, Consumer<E> handler) {
            if (machineEvents.isEmpty()) component(MachineEventHandlers.TYPE);
            guiInfoHandlers |= eventType.isAssignableFrom(MachineGuiInfoEvent.class);
            recipeHandlers |= RecipeEvent.class.isAssignableFrom(eventType) || eventType.isAssignableFrom(RecipeEvent.class);
            executionHandlers |= eventType.isAssignableFrom(RecipeExecutionEvent.class);
            machineEvents.add(new EventHandler<>(eventType, Objects.requireNonNull(thread), Objects.requireNonNull(handler)));
            return this;
        }

        @SuppressWarnings("UnusedReturnValue")
        public Builder onControllerInsert(ControllerInventoryCallback callback) {
            Objects.requireNonNull(callback);
            return onEvent(ControllerInventoryEvent.Insert.class,
                event -> callback.accept(event.machine(), event.key(), event.amount(), event.slot()));
        }

        @SuppressWarnings("UnusedReturnValue")
        public Builder onControllerExtract(ControllerInventoryCallback callback) {
            Objects.requireNonNull(callback);
            return onEvent(ControllerInventoryEvent.Extract.class,
                event -> callback.accept(event.machine(), event.key(), event.amount(), event.slot()));
        }

        public Builder networkEvent(Consumer<NetworkDeviceEvent> listener) {
            networkEvents.add(listener);
            return this;
        }

        @SuppressWarnings("UnusedReturnValue")
        public Builder computerInputRecipe(ComputerInputRecipe recipe) {
            computerInputRecipes.add(recipe);
            if (!components.containsKey(ComputerInputWork.TYPE.id())) component(ComputerInputWork.TYPE);
            return this;
        }

        public Builder component(ComponentType<MachineInstance, ?> type) {
            if (components.putIfAbsent(type.id(), type) != null) {
                throw new IllegalArgumentException("Duplicate machine component ID: " + type.id());
            }
            return this;
        }

        public <C> Builder component(ComponentType<MachineInstance, C> type, MachineComponentCodec<C> codec) {
            Objects.requireNonNull(codec, "Component codec");
            component(type);
            componentCodecs.put(type, codec);
            return this;
        }

        public Builder recreated(ComponentType<MachineInstance, ?> type) {
            if (type == MachineWorkSlots.TYPE)
                throw new IllegalArgumentException("Work slots require a persistence codec");
            component(type);
            componentCodecs.put(type, null);
            return this;
        }

        /**
         * Stable save format revision, independent of the mod release version.
         */
        @SuppressWarnings("UnusedReturnValue")
        public Builder saveRevision(String revision) {
            if (revision.isBlank()) throw new IllegalArgumentException("Machine save revision must not be blank");
            saveRevision = revision;
            return this;
        }

        public Builder instanceFactory(Function<MachineType, ? extends MachineInstance> factory) {
            instanceFactory = Objects.requireNonNull(factory, "Machine instance factory");
            explicitInstanceFactory = true;
            return this;
        }

        /**
         * Standard independent recipe threads, with automatic persistence and scanner recreation.
         */
        public Builder processing(RecipeRegistry source, ScanLimits limits) {
            return processing(source, RecipeScanning.component(
                new ResourceLocation(id.getNamespace(), id.getPath() + "/recipe_scanner"), source, limits));
        }

        /**
         * Custom scanner using the same source resolver as work-slot persistence.
         */
        public Builder processing(RecipeRegistry source, ComponentType<MachineInstance, RecipeScanner> scanner) {
            if (recipeSource != null) throw new IllegalStateException("Recipe processing is already declared");
            Objects.requireNonNull(source, "Recipe source");
            Objects.requireNonNull(scanner, "Recipe scanner");
            component(MachineWorkSlots.TYPE);
            component(scanner);
            recipeSource = source;
            recipeScanner = scanner;
            if (!explicitInstanceFactory) instanceFactory = MultithreadController::new;
            return this;
        }

        /**
         * Standard cross-recipe batches, with automatic persistence and scanner recreation.
         */
        @SuppressWarnings("UnusedReturnValue")
        public Builder crossRecipeProcessing(RecipeRegistry source, ScanLimits limits) {
            processing(source, limits);
            if (!explicitInstanceFactory) instanceFactory = CrossRecipeController::new;
            return this;
        }

        /**
         * Declares this machine as a static user of the pool, including addon pools registered later.
         */
        public Builder recipePool(ResourceLocation poolId) {
            if (!recipePools.add(poolId)) {
                throw new IllegalArgumentException("Duplicate machine recipe pool: " + poolId);
            }
            return this;
        }

        public Builder recipeGroup(ResourceLocation group) {
            if (!recipeGroups.add(group)) {
                throw new IllegalArgumentException("Duplicate machine recipe group: " + group);
            }
            return this;
        }

        public Builder workSlot(WorkSlotDefinition definition) {
            if (workSlots.putIfAbsent(definition.name(), definition) != null) {
                throw new IllegalArgumentException("Duplicate machine work slot: " + definition.name());
            }
            return this;
        }

        public Builder attribute(ResourceLocation attribute, double base) {
            if (!Double.isFinite(base)) {
                throw new IllegalArgumentException("Default attribute base must be finite");
            }
            if (attributes.containsKey(attribute)) {
                throw new IllegalArgumentException("Duplicate default attribute: " + attribute);
            }
            attributes.put(attribute, base);
            return this;
        }

        public Builder executionMode(ExecutionMode mode) {
            executionMode = mode;
            explicitExecutionMode = true;
            return this;
        }

        public Builder requiresNetwork(boolean required) {
            requiresNetwork = required ? 1 : 0;
            return this;
        }

        /** Idle fallback only. Storage notifications and unfinished searches bypass this interval. */
        public Builder idleRecipeScanTicks(int ticks) {
            if (ticks < 1) throw new IllegalArgumentException("Idle recipe scan interval must be positive");
            idleRecipeScanTicks = ticks;
            return this;
        }

        public Builder executionPolicy(ControllerExecutionPolicy policy) {
            executionPolicy = policy;
            return this;
        }

        @SuppressWarnings("UnusedReturnValue") // Scripts use the setter effect; Java addons may chain declarations.
        public Builder controllerModel(@Nullable ResourceLocation model) {
            controllerModel = model;
            return this;
        }

        /**
         * Sets the fixed fallback without removing an installed dynamic callback. Default is zero.
         */
        @SuppressWarnings("UnusedReturnValue") // Java declarations can chain the same setter used by scripts.
        public Builder controllerInventorySlots(int count) {
            controllerInventorySlots = ControllerInventory.requireSlotCount(count);
            return this;
        }

        /**
         * Null removes the dynamic callback and restores use of the configured fixed count.
         */
        @SuppressWarnings("UnusedReturnValue") // Java addons can chain the dynamic setter used by scripts.
        public Builder controllerInventorySlots(@Nullable ToIntFunction<MachineInstance> count) {
            controllerInventorySize = count;
            return this;
        }

        /**
         * Transfers declaration collections; do not modify this builder after building.
         */
        public MachineType build() {
            return new MachineType(this);
        }
    }
}
