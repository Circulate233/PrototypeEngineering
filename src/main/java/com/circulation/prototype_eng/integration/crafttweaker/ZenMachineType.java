package com.circulation.prototype_eng.integration.crafttweaker;

import com.circulation.prototype_eng.api.scheduler.CallbackThread;
import com.circulation.prototype_eng.api.component.ComponentType;
import com.circulation.prototype_eng.api.data.DataComponents;
import com.circulation.prototype_eng.api.gui.MachineGuiRegistry;
import com.circulation.prototype_eng.api.machine.ComputerController;
import com.circulation.prototype_eng.api.machine.DataCenterController;
import com.circulation.prototype_eng.api.machine.MachineInstance;
import com.circulation.prototype_eng.api.machine.MachineType;
import com.circulation.prototype_eng.api.machine.NetworkCenterController;
import com.circulation.prototype_eng.api.machine.ResearchStationController;
import com.circulation.prototype_eng.api.machine.event.MachineEvent;
import com.circulation.prototype_eng.api.machine.event.MachineGuiInfoEvent;
import com.circulation.prototype_eng.api.machine.event.MachineStructureUpdateEvent;
import com.circulation.prototype_eng.api.machine.event.MachineTickEvent;
import com.circulation.prototype_eng.api.machine.event.RecipeExecutionEvent;
import com.circulation.prototype_eng.api.machine.identity.MachineOwnership;
import com.circulation.prototype_eng.api.machine.lifecycle.MachineLifecycleEvent;
import com.circulation.prototype_eng.api.machine.persistence.MachineAssembly;
import com.circulation.prototype_eng.api.machine.workslot.MachineWorkSlots;
import com.circulation.prototype_eng.api.machine.workslot.WorkSlotDefinition;
import com.circulation.prototype_eng.api.machine.workslot.WorkSlotRestartPolicy;
import com.circulation.prototype_eng.api.network.DataCenter;
import com.circulation.prototype_eng.api.network.MachineDataCenterStorage;
import com.circulation.prototype_eng.api.network.NetworkCenter;
import com.circulation.prototype_eng.api.network.resource.ComputerRecipe;
import com.circulation.prototype_eng.api.recipe.RecipeRegistry;
import com.circulation.prototype_eng.api.recipe.event.RecipeCheckEvent;
import com.circulation.prototype_eng.api.recipe.event.RecipeEvent;
import com.circulation.prototype_eng.api.recipe.event.RecipeFailureEvent;
import com.circulation.prototype_eng.api.recipe.event.RecipeFinishEvent;
import com.circulation.prototype_eng.api.recipe.event.RecipeOutputEvent;
import com.circulation.prototype_eng.api.recipe.event.RecipeStartEvent;
import com.circulation.prototype_eng.api.recipe.event.RecipeTickEvent;
import com.circulation.prototype_eng.api.recipe.process.ProcessResult;
import com.circulation.prototype_eng.api.recipe.scanning.RecipeScanner;
import com.circulation.prototype_eng.api.recipe.scanning.RecipeScanning;
import com.circulation.prototype_eng.api.recipe.scanning.ScanLimits;
import com.circulation.prototype_eng.api.registration.DefinitionRegistrations;
import com.circulation.prototype_eng.api.research.ResearchRegistry;
import com.circulation.prototype_eng.api.research.station.ResearchStation;
import com.circulation.prototype_eng.api.scheduler.ControllerExecutionPolicy;
import com.circulation.prototype_eng.api.scheduler.ExecutionMode;
import com.circulation.prototype_eng.integration.crafttweaker.network.ZenNetworkConfiguration;
import com.circulation.prototype_eng.integration.crafttweaker.network.ZenNetworkDeviceCallback;
import com.circulation.prototype_eng.integration.crafttweaker.network.ZenNetworkDeviceEvent;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeBindings;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeCheckEvent;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeCheckHandler;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeEventContext;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeFailureEvent;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeFailureHandler;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeFinishEvent;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeFinishHandler;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeOutputEvent;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeOutputHandler;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeStartEvent;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeStartHandler;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeTickEvent;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenRecipeTickHandler;
import com.circulation.prototype_eng.integration.crafttweaker.resource.ZenComputerInputRecipe;
import com.circulation.prototype_eng.integration.crafttweaker.resource.ZenComputerRecipe;
import com.circulation.prototype_eng.integration.crafttweaker.resource.ZenComputingResources;
import crafttweaker.annotations.ZenRegister;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectLinkedOpenHashSet;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Startup machine declaration; referenced structures use the existing Java/JSON structure loader.
 */
@ZenRegister
@ZenClass("mods.prototype_eng.MachineType")
@SuppressWarnings("unused")
public final class ZenMachineType {
    private final ResourceLocation id;
    private final MachineType.Builder builder;
    private final ObjectArrayList<ZenMachineComponent> components = new ObjectArrayList<>();
    @Nullable
    private ZenMachineFactory factory;
    @Nullable
    private ComponentType<MachineInstance, RecipeScanner> scanner;
    @Nullable
    private ZenNetworkConfiguration network;
    private boolean data;
    private boolean controllerContext;
    private boolean registered;
    private List<ComputerRecipe> computerRecipes = List.of();

    private ZenMachineType(String id, String translationKey, String structureId) {
        this.id = new ResourceLocation(id);
        builder = MachineType.builder(this.id, () -> translationKey, new ResourceLocation(structureId));
    }

    @ZenMethod
    public static ZenMachineType create(String id, String translationKey, String structureId) {
        return new ZenMachineType(id, translationKey, structureId);
    }

    /**
     * Declares a passive center using the same public Java role and runtime factory.
     */
    @ZenMethod
    public static ZenMachineType networkCenter(String id, String translationKey, String structureId, int level) {
        return networkCenter(id, translationKey, structureId, level, 0);
    }

    @ZenMethod
    public static ZenMachineType networkCenter(String id, String translationKey, String structureId, int level, long energyPerTick) {
        return networkCenter(id, translationKey, structureId, level, 0, energyPerTick);
    }

    @ZenMethod
    public static ZenMachineType networkCenter(String id, String translationKey, String structureId, int level, long threadCapacity, long energyPerTick) {
        if (level < 1 || threadCapacity < 0 || energyPerTick < 0)
            throw new IllegalArgumentException("Invalid network center level, thread capacity or energy cost");
        var declaration = create(id, translationKey, structureId);
        declaration.factory(new ZenMachineFactory(type -> new NetworkCenterController(type, level, threadCapacity, energyPerTick)));
        declaration.network(new ZenNetworkConfiguration(builder -> builder
            .component(MachineOwnership.TYPE)
            .component(NetworkCenter.DEVICE),
            builder -> builder.recreated(NetworkCenter.DEVICE)));
        return declaration;
    }

    @ZenMethod
    public static ZenMachineType researchStation(String id, String translationKey, String structureId, int level,
                                                 ZenComputingResources rates, long energyPerTick) {
        if (level < 1 || energyPerTick < 0)
            throw new IllegalArgumentException("Invalid research station level or energy cost");
        var speed = rates.value();
        var declaration = create(id, translationKey, structureId);
        declaration.factory(new ZenMachineFactory(type -> new ResearchStationController(type, level, speed, energyPerTick)));
        declaration.network(new ZenNetworkConfiguration(builder -> builder
            .component(MachineOwnership.TYPE).component(ResearchStation.DEVICE),
            builder -> builder.recreated(ResearchStation.DEVICE)));
        return declaration;
    }

    @ZenMethod
    public static ZenMachineType computer(String id, String translationKey, String structureId, long concurrencyLimit,
                                          ZenComputingResources resourceLimits, ZenComputerRecipe[] recipes) {
        var definitions = new ObjectArrayList<ComputerRecipe>(recipes.length);
        for (var recipe : recipes) definitions.add(recipe.value());
        var limits = resourceLimits.value();
        var declaration = create(id, translationKey, structureId);
        declaration.factory(new ZenMachineFactory(type -> new ComputerController(type, concurrencyLimit, limits, definitions)));
        declaration.computerRecipes = definitions;
        declaration.network(new ZenNetworkConfiguration(builder -> builder.component(MachineOwnership.TYPE)
                                                                          .component(ComputerController.COMPONENTS).component(ComputerController.DEVICE),
            builder -> builder.recreated(ComputerController.COMPONENTS, ComputerController.DEVICE)));
        return declaration;
    }

    @ZenMethod
    public static ZenMachineType dataCenter(String id, String translationKey, String structureId, int level, int capacity) {
        var name = new ResourceLocation(id);
        var storage = MachineDataCenterStorage.component(new ResourceLocation(name.getNamespace(), name.getPath() + "/database"),
            level, capacity, ResearchRegistry.INSTANCE);
        var declaration = create(id, translationKey, structureId);
        declaration.factory(new ZenMachineFactory(type -> new DataCenterController(type, storage)));
        declaration.network(new ZenNetworkConfiguration(builder -> builder.component(MachineOwnership.TYPE)
                                                                          .component(storage).component(DataCenter.DEVICE),
            builder -> builder.component(storage, MachineDataCenterStorage.CODEC).recreated(DataCenter.DEVICE)));
        return declaration;
    }

    @ZenMethod
    public ZenMachineType recipePool(String poolId) {
        open();
        builder.recipePool(new ResourceLocation(poolId));
        return this;
    }

    @ZenMethod
    public ZenMachineType recipeGroup(String groupId) {
        open();
        builder.recipeGroup(new ResourceLocation(groupId));
        return this;
    }

    @ZenMethod
    public ZenMachineType componentData() {
        open();
        builder.component(DataComponents.MACHINE);
        data = true;
        return this;
    }

    @ZenMethod
    public ZenMachineType processing(ZenRecipeBindings definitions, int candidates, int probes) {
        open();
        if (scanner != null) throw new IllegalStateException("Recipe processing is already declared");
        Objects.requireNonNull(definitions, "Recipe bindings");
        var limits = new ScanLimits(candidates, probes);
        if (factory == null) factory = ZenMachineFactory.multithreaded();
        var registry = RecipeRegistry.INSTANCE;
        var descriptor = RecipeScanning.component(new ResourceLocation(id.getNamespace(), id.getPath() + "/recipe_scanner"), host -> {
            var resolver = Objects.requireNonNull(registry.processCodecs(), "Recipe source has no process codecs");
            return host.owner().createRecipeScanner(host, registry.snapshot().catalog(), () -> ThreadLocalRandom.current().nextLong())
                       .decorateProcessFactory(delegate -> DataComponents.withProcessData(delegate, recipe -> {
                           var codec = resolver.snapshot().get(recipe);
                           return codec != null && codec.supportsComponent(DataComponents.PROCESS);
                       }), true).follow(registry, resolver);
        }, limits, _ -> true);
        builder.processing(registry, descriptor);
        scanner = descriptor;
        return this;
    }

    @ZenMethod
    public ZenMachineType factory(ZenMachineFactory handle) {
        open();
        factory = handle;
        return this;
    }

    @ZenMethod
    public ZenMachineType component(ZenMachineComponent handle) {
        open();
        handle.declare(builder);
        components.add(handle);
        return this;
    }

    @ZenMethod
    public ZenMachineType workSlot(String name, String[] recipeGroups, boolean isCore, String restartPolicy) {
        open();
        var groups = new ObjectLinkedOpenHashSet<ResourceLocation>();
        for (var group : recipeGroups) groups.add(new ResourceLocation(group));
        builder.workSlot(new WorkSlotDefinition(name, groups, isCore,
            WorkSlotRestartPolicy.valueOf(restartPolicy.toUpperCase(Locale.ROOT))));
        return this;
    }

    @ZenMethod
    public ZenMachineType attribute(String attributeId, double base) {
        open();
        builder.attribute(new ResourceLocation(attributeId), base);
        return this;
    }

    @ZenMethod
    public ZenMachineType executionMode(String mode) {
        open();
        builder.executionMode(ExecutionMode.valueOf(mode.toUpperCase(Locale.ROOT)));
        return this;
    }

    @ZenMethod
    public ZenMachineType requiresNetwork(boolean required) {
        open();
        builder.requiresNetwork(required);
        return this;
    }

    @ZenMethod
    public ZenMachineType executionPolicy(String policy) {
        open();
        builder.executionPolicy(ControllerExecutionPolicy.valueOf(policy.toUpperCase(Locale.ROOT)));
        return this;
    }

    @ZenMethod
    public ZenMachineType controllerInventorySlots(int count) {
        open();
        builder.controllerInventorySlots(count);
        return this;
    }

    @ZenMethod
    public ZenMachineType controllerInventorySlots(@Nullable ZenControllerInventorySize count) {
        open();
        if (count != null && !controllerContext) {
            builder.component(ZenControllerContext.TYPE);
            controllerContext = true;
        }
        builder.controllerInventorySlots(count == null ? null : machine ->
            count.slots(machine.components().get(ZenControllerContext.TYPE)));
        return this;
    }

    @ZenMethod
    public ZenMachineType onControllerInsert(ZenControllerInventoryCallback callback) {
        open();
        Objects.requireNonNull(callback);
        ensureControllerContext();
        builder.onControllerInsert((machine, key, amount, slot) ->
            callback.accept(machine.components().get(ZenControllerContext.TYPE), new ZenResourceKey(key), amount, slot));
        return this;
    }

    @ZenMethod
    public ZenMachineType onControllerExtract(ZenControllerInventoryCallback callback) {
        open();
        Objects.requireNonNull(callback);
        ensureControllerContext();
        builder.onControllerExtract((machine, key, amount, slot) ->
            callback.accept(machine.components().get(ZenControllerContext.TYPE), new ZenResourceKey(key), amount, slot));
        return this;
    }

    private void ensureControllerContext() {
        if (!controllerContext) {
            builder.component(ZenControllerContext.TYPE);
            controllerContext = true;
        }
    }

    @ZenMethod
    public ZenMachineType controllerModel(String modelId) {
        open();
        builder.controllerModel(new ResourceLocation(modelId));
        return this;
    }

    @ZenMethod
    public ZenMachineType network(ZenNetworkConfiguration configuration) {
        open();
        if (network != null) throw new IllegalStateException("Network configuration is already declared");
        network = configuration;
        network.configure(builder);
        return this;
    }

    @ZenMethod
    public void register() {
        register("1");
    }

    @ZenMethod
    public void register(String revision) {
        open();
        var definition = buildAssembly(revision);
        DefinitionRegistrations.machines(event -> event.registry().register(definition.type()));
        DefinitionRegistrations.runtime(event -> event.assembly(definition));
        registered = true;
    }

    @ZenMethod
    public ZenMachineType onRecipeOutputs(ZenRecipeOutputHandler handler) {
        return onRecipeOutputs(false, handler);
    }

    @ZenMethod
    public ZenMachineType onRecipeOutputs(boolean async, ZenRecipeOutputHandler handler) {
        open();
        builder.onEvent(RecipeOutputEvent.class, CallbackThread.fromAsync(async),
            event -> handler.handle(new ZenRecipeOutputEvent(event)));
        return this;
    }

    @ZenMethod
    public ZenMachineType onRecipePreCheck(ZenRecipeCheckHandler handler) {
        return onRecipePreCheck(false, handler);
    }

    @ZenMethod
    public ZenMachineType onRecipePreCheck(boolean async, ZenRecipeCheckHandler handler) {
        open();
        builder.onEvent(RecipeCheckEvent.class, CallbackThread.fromAsync(async), event -> {
            if (event.phase() != RecipeEvent.Phase.PRE) return ProcessResult.SUCCESS;
            return handler.handle(new ZenRecipeCheckEvent(event)).value();
        });
        return this;
    }

    @ZenMethod
    public ZenMachineType onRecipePostCheck(ZenRecipeCheckHandler handler) {
        return onRecipePostCheck(false, handler);
    }

    @ZenMethod
    public ZenMachineType onRecipePostCheck(boolean async, ZenRecipeCheckHandler handler) {
        open();
        builder.onEvent(RecipeCheckEvent.class, CallbackThread.fromAsync(async), event -> {
            if (event.phase() != RecipeEvent.Phase.POST) return ProcessResult.SUCCESS;
            return handler.handle(new ZenRecipeCheckEvent(event)).value();
        });
        return this;
    }

    @ZenMethod
    public ZenMachineType onRecipePreTick(ZenRecipeTickHandler handler) {
        return onRecipePreTick(false, handler);
    }

    @ZenMethod
    public ZenMachineType onRecipePreTick(boolean async, ZenRecipeTickHandler handler) {
        open();
        builder.onEvent(RecipeTickEvent.class, CallbackThread.fromAsync(async), event -> {
            if (event.phase() != RecipeEvent.Phase.PRE) return ProcessResult.SUCCESS;
            return handler.handle(new ZenRecipeTickEvent(event)).value();
        });
        return this;
    }

    @ZenMethod
    public ZenMachineType onRecipePostTick(ZenRecipeTickHandler handler) {
        return onRecipePostTick(false, handler);
    }

    @ZenMethod
    public ZenMachineType onRecipePostTick(boolean async, ZenRecipeTickHandler handler) {
        open();
        builder.onEvent(RecipeTickEvent.class, CallbackThread.fromAsync(async), event -> {
            if (event.phase() != RecipeEvent.Phase.POST) return ProcessResult.SUCCESS;
            return handler.handle(new ZenRecipeTickEvent(event)).value();
        });
        return this;
    }

    @ZenMethod
    public ZenMachineType onRecipeCheck(ZenRecipeCheckHandler handler) {
        return onRecipeCheck(false, handler);
    }

    @ZenMethod
    public ZenMachineType onRecipeCheck(boolean async, ZenRecipeCheckHandler handler) {
        open();
        builder.onEvent(RecipeCheckEvent.class, CallbackThread.fromAsync(async), event -> {
            return handler.handle(new ZenRecipeCheckEvent(event)).value();
        });
        return this;
    }

    @ZenMethod
    public ZenMachineType onRecipeStart(ZenRecipeStartHandler handler) {
        return onRecipeStart(false, handler);
    }

    @ZenMethod
    public ZenMachineType onRecipeStart(boolean async, ZenRecipeStartHandler handler) {
        open();
        builder.onEvent(RecipeStartEvent.class, CallbackThread.fromAsync(async), event -> {
            return handler.handle(new ZenRecipeStartEvent(event)).value();
        });
        return this;
    }

    @ZenMethod
    public ZenMachineType onRecipeTick(ZenRecipeTickHandler handler) {
        return onRecipeTick(false, handler);
    }

    @ZenMethod
    public ZenMachineType onRecipeTick(boolean async, ZenRecipeTickHandler handler) {
        open();
        builder.onEvent(RecipeTickEvent.class, CallbackThread.fromAsync(async), event -> {
            return handler.handle(new ZenRecipeTickEvent(event)).value();
        });
        return this;
    }

    @ZenMethod
    public ZenMachineType onRecipeFinish(ZenRecipeFinishHandler handler) {
        return onRecipeFinish(false, handler);
    }

    @ZenMethod
    public ZenMachineType onRecipeFinish(boolean async, ZenRecipeFinishHandler handler) {
        open();
        builder.onEvent(RecipeFinishEvent.class, CallbackThread.fromAsync(async), event -> {
            return handler.handle(new ZenRecipeFinishEvent(event)).value();
        });
        return this;
    }

    @ZenMethod
    public ZenMachineType onRecipeFailure(ZenRecipeFailureHandler handler) {
        return onRecipeFailure(false, handler);
    }

    @ZenMethod
    public ZenMachineType onRecipeFailure(boolean async, ZenRecipeFailureHandler handler) {
        open();
        builder.onEvent(RecipeFailureEvent.class, CallbackThread.fromAsync(async), event -> {
            return handler.handle(new ZenRecipeFailureEvent(event)).value();
        });
        return this;
    }

    @ZenMethod
    public ZenMachineType onMachineLoaded(ZenMachineLifecycleHandler handler) {
        open();
        builder.onEvent(MachineLifecycleEvent.Loaded.class, event -> handler.handle(new ZenMachineLifecycleEvent(event)));
        return this;
    }

    @ZenMethod
    public ZenMachineType onMachineUnloaded(ZenMachineLifecycleHandler handler) {
        open();
        builder.onEvent(MachineLifecycleEvent.Unloaded.class, event -> handler.handle(new ZenMachineLifecycleEvent(event)));
        return this;
    }

    @ZenMethod
    public ZenMachineType onStructureFormed(ZenMachineLifecycleHandler handler) {
        open();
        builder.onEvent(MachineLifecycleEvent.FormedChanged.class, event -> {
            if (event.context().formed()) handler.handle(new ZenMachineLifecycleEvent(event));
        });
        return this;
    }

    @ZenMethod
    public ZenMachineType onStructureUpdate(ZenMachineLifecycleHandler handler) {
        open();
        builder.onEvent(MachineStructureUpdateEvent.class, event -> handler.handle(new ZenMachineLifecycleEvent(event)));
        return this;
    }

    @ZenMethod
    public ZenMachineType onControllerBroken(ZenMachineLifecycleHandler handler) {
        open();
        builder.onEvent(MachineLifecycleEvent.ControllerBroken.class, event -> handler.handle(new ZenMachineLifecycleEvent(event)));
        return this;
    }

    @ZenMethod
    public ZenMachineType onGuiInfo(ZenMachineGuiInfoHandler handler) {
        open();
        builder.onEvent(MachineGuiInfoEvent.class, event -> handler.handle(new ZenMachineGuiInfoEvent(event)));
        return this;
    }

    @ZenMethod
    public static void onGuiInfo(String machineId, ZenMachineGuiInfoHandler handler) {
        MachineGuiRegistry.registerInfo(new ResourceLocation(machineId), event -> handler.handle(new ZenMachineGuiInfoEvent(event)));
    }

    @ZenMethod
    public ZenMachineType onMachinePreTick(ZenMachineLifecycleHandler handler) {
        return onMachinePreTick(false, handler);
    }

    @ZenMethod
    public ZenMachineType onMachinePreTick(boolean async, ZenMachineLifecycleHandler handler) {
        open();
        builder.onEvent(MachineTickEvent.Pre.class, CallbackThread.fromAsync(async), event -> handler.handle(new ZenMachineLifecycleEvent(event)));
        return this;
    }

    @ZenMethod
    public ZenMachineType onMachineTick(ZenMachineLifecycleHandler handler) {
        return onMachineTick(false, handler);
    }

    @ZenMethod
    public ZenMachineType onMachineTick(boolean async, ZenMachineLifecycleHandler handler) {
        open();
        builder.onEvent(MachineTickEvent.Normal.class, CallbackThread.fromAsync(async), event -> handler.handle(new ZenMachineLifecycleEvent(event)));
        return this;
    }

    @ZenMethod
    public ZenMachineType onMachinePostTick(ZenMachineLifecycleHandler handler) {
        return onMachinePostTick(false, handler);
    }

    @ZenMethod
    public ZenMachineType onMachinePostTick(boolean async, ZenMachineLifecycleHandler handler) {
        open();
        builder.onEvent(MachineTickEvent.Post.class, CallbackThread.fromAsync(async), event -> handler.handle(new ZenMachineLifecycleEvent(event)));
        return this;
    }

    @ZenMethod
    public ZenMachineType onStructureUnformed(ZenMachineLifecycleHandler handler) {
        open();
        builder.onEvent(MachineLifecycleEvent.FormedChanged.class, event -> {
            if (!event.context().formed()) handler.handle(new ZenMachineLifecycleEvent(event));
        });
        return this;
    }

    @ZenMethod
    public ZenMachineType onEvent(String name, ZenMachineEventCallback callback) {
        return onEvent(name, false, callback);
    }

    @ZenMethod
    public ZenMachineType onEvent(String name, boolean async, ZenMachineEventCallback callback) {
        open();
        if (!controllerContext) {
            builder.component(ZenControllerContext.TYPE);
            controllerContext = true;
        }
        switch (name) {
            case "loaded" -> builder.onEvent(MachineLifecycleEvent.Loaded.class, event ->
                callback.accept(event.machine().components().get(ZenControllerContext.TYPE), event.boundary().name()));
            case "unloaded" -> builder.onEvent(MachineLifecycleEvent.Unloaded.class, event ->
                callback.accept(event.machine().components().get(ZenControllerContext.TYPE), event.reason().name()));
            case "formed", "unformed" -> builder.onEvent(MachineLifecycleEvent.FormedChanged.class, event -> {
                if (event.context().formed() == name.equals("formed"))
                    callback.accept(event.machine().components().get(ZenControllerContext.TYPE), name);
            });
            case "structureUpdate" -> builder.onEvent(MachineStructureUpdateEvent.class, event ->
                callback.accept(event.machine().components().get(ZenControllerContext.TYPE), Boolean.toString(event.formed())));
            case "broken" -> simpleEvent(MachineLifecycleEvent.ControllerBroken.class, name, false, callback);
            case "preTick" -> simpleEvent(MachineTickEvent.Pre.class, name, async, callback);
            case "tick" -> simpleEvent(MachineTickEvent.Normal.class, name, async, callback);
            case "postTick" -> simpleEvent(MachineTickEvent.Post.class, name, async, callback);
            default -> throw new IllegalArgumentException("Unknown machine event: " + name);
        }
        return this;
    }

    @ZenMethod
    public ZenMachineType onRecipeEvent(String name, ZenExecutionCallback callback) {
        return onRecipeEvent(name, false, callback);
    }

    @ZenMethod
    public ZenMachineType onRecipeEvent(String name, boolean async, ZenExecutionCallback callback) {
        open();
        var kind = RecipeExecutionEvent.Kind.valueOf(name.toUpperCase(Locale.ROOT));
        builder.onEvent(RecipeExecutionEvent.class, CallbackThread.fromAsync(async), event -> {
            if (event.kind() != kind) return;
            var context = new ZenRecipeEventContext(event.process(), event.stage());
            switch (event.result()) {
                case ProcessResult.Blocked blocked ->
                    callback.accept(context, blocked.reason(), blocked.arguments().toArray(String[]::new));
                case ProcessResult.Failure failed ->
                    callback.accept(context, failed.reason(), failed.arguments().toArray(String[]::new));
                case ProcessResult.Success ignored -> callback.accept(context, "", new String[0]);
            }
        });
        return this;
    }

    private <E extends MachineEvent> void simpleEvent(Class<E> type, String name, boolean async, ZenMachineEventCallback callback) {
        builder.onEvent(type, CallbackThread.fromAsync(async), event -> callback.accept(event.machine().components().get(ZenControllerContext.TYPE), name));
    }

    @ZenMethod
    public ZenMachineType networkEvent(ZenNetworkDeviceCallback callback) {
        builder.networkEvent(event -> callback.apply(new ZenNetworkDeviceEvent(event)));
        return this;
    }

    @ZenMethod
    public ZenMachineType computerInputRecipe(ZenComputerInputRecipe recipe) {
        builder.computerInputRecipe(recipe.value());
        return this;
    }

    MachineAssembly buildAssembly(String revision) {
        builder.saveRevision(revision);
        var type = builder.build();
        var assembly = MachineAssembly.builder(type, revision).computerRecipes(computerRecipes);
        if (factory != null) assembly.instanceFactory(factory.value());
        for (int index = 0; index < components.size(); index++) {
            var component = components.get(index);
            component.bind(assembly);
        }
        if (network != null) network.configure(assembly);
        if (data) assembly.component(DataComponents.MACHINE, DataComponents.MACHINE_CODEC);
        if (controllerContext) assembly.recreated(ZenControllerContext.TYPE);
        if (scanner == null && !type.workSlots().isEmpty() && !type.componentTypes().contains(MachineWorkSlots.TYPE)) {
            throw new IllegalArgumentException("Work slots require explicit recipe processing");
        }
        return assembly.build();
    }

    private void open() {
        if (registered) throw new IllegalStateException("Machine declaration is already registered");
    }
}
