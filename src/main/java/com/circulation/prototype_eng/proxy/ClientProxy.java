package com.circulation.prototype_eng.proxy;

import ae2.container.AEBaseContainer;
import com.circulation.prototype_eng.PrototypeEngineering;
import com.circulation.prototype_eng.api.client.gui.MachineScreenRegistry;
import com.circulation.prototype_eng.api.client.jei.ClientRecipeDeclarations;
import com.circulation.prototype_eng.api.client.render.MachineRenderBindings;
import com.circulation.prototype_eng.api.client.render.MachineRenderRegistrationEvent;
import com.circulation.prototype_eng.api.client.structure.ClientStructureCatalog;
import com.circulation.prototype_eng.api.client.structure.StructurePreviews;
import com.circulation.prototype_eng.api.machine.MachineControllerBlockHost;
import com.circulation.prototype_eng.api.machine.MachineControllerHost;
import com.circulation.prototype_eng.api.machine.render.MachineRenderSnapshot;
import com.circulation.prototype_eng.block.HatchBlocks;
import com.circulation.prototype_eng.client.MachineControllerModels;
import com.circulation.prototype_eng.client.OrientationToolModels;
import com.circulation.prototype_eng.client.PEClientCommand;
import com.circulation.prototype_eng.client.gui.ClientHatchConfigurations;
import com.circulation.prototype_eng.client.gui.GuiBuilderInstrument;
import com.circulation.prototype_eng.client.gui.GuiBuilderUpgrades;
import com.circulation.prototype_eng.client.gui.GuiEnergyHatch;
import com.circulation.prototype_eng.client.gui.GuiLifeEssenceHatch;
import com.circulation.prototype_eng.client.gui.GuiMEPatternAssembly;
import com.circulation.prototype_eng.client.gui.GuiMEResourceHatch;
import com.circulation.prototype_eng.client.gui.GuiParallelController;
import com.circulation.prototype_eng.client.gui.GuiResearchOverview;
import com.circulation.prototype_eng.client.gui.GuiResourceHatch;
import com.circulation.prototype_eng.client.gui.GuiScannerInstrument;
import com.circulation.prototype_eng.client.gui.GuiStarlightHatch;
import com.circulation.prototype_eng.client.preview.PreviewClientOpenQueue;
import com.circulation.prototype_eng.client.preview.PreviewEmbeddedInput;
import com.circulation.prototype_eng.client.preview.PreviewGuiResources;
import com.circulation.prototype_eng.client.preview.ProjectionInteractions;
import com.circulation.prototype_eng.client.preview.WorldProjectionManager;
import com.circulation.prototype_eng.client.recipe.ClientRecipeDefinitions;
import com.circulation.prototype_eng.client.render.BasicMachineControllerRenderer;
import com.circulation.prototype_eng.client.render.ClientMachineRenderSnapshots;
import com.circulation.prototype_eng.client.render.DirectVertexBufferPool;
import com.circulation.prototype_eng.client.render.HatchBloomMetadata;
import com.circulation.prototype_eng.client.render.MachineControllerRenderer;
import com.circulation.prototype_eng.client.render.MachineModelBloom;
import com.circulation.prototype_eng.client.render.MachineModelRenderState;
import com.circulation.prototype_eng.client.render.MachineRenderOptions;
import com.circulation.prototype_eng.client.render.ModelAssets;
import com.circulation.prototype_eng.client.render.ModelBufferPool;
import com.circulation.prototype_eng.client.render.ModelBuildCache;
import com.circulation.prototype_eng.client.render.ModelBuildExecutor;
import com.circulation.prototype_eng.client.render.ModelClientThread;
import com.circulation.prototype_eng.client.render.ReusableModelVboUploader;
import com.circulation.prototype_eng.client.render.construction.ConstructionEffectRenderer;
import com.circulation.prototype_eng.client.research.ClientResearchCatalog;
import com.circulation.prototype_eng.client.research.ClientResearchContents;
import com.circulation.prototype_eng.container.ContainerBuilderUpgrades;
import com.circulation.prototype_eng.container.ContainerEnergyHatch;
import com.circulation.prototype_eng.container.ContainerMEPatternAssembly;
import com.circulation.prototype_eng.container.ContainerMEResourceHatch;
import com.circulation.prototype_eng.container.ContainerParallelController;
import com.circulation.prototype_eng.container.ContainerResearchOverview;
import com.circulation.prototype_eng.container.ContainerResourceHatch;
import com.circulation.prototype_eng.container.ContainerStructureTool;
import com.circulation.prototype_eng.integration.astralsorcery.AstralIntegration;
import com.circulation.prototype_eng.integration.astralsorcery.ContainerStarlightHatch;
import com.circulation.prototype_eng.integration.bloodmagic.ContainerLifeEssenceHatch;
import com.circulation.prototype_eng.integration.botania.BotaniaClientIntegration;
import com.circulation.prototype_eng.integration.jei.PrototypeJeiPlugin;
import com.circulation.prototype_eng.integration.mekanism.MekanismClientIntegration;
import com.circulation.prototype_eng.integration.thaumcraft.ThaumcraftClientIntegration;
import com.circulation.prototype_eng.machine.ControllerDisplayData;
import com.circulation.prototype_eng.machine.MachineControllerBlockEntity;
import com.circulation.prototype_eng.machine.render.ControllerRenderChunks;
import com.circulation.prototype_eng.network.clientbound.HatchConfigurationPacket;
import com.circulation.prototype_eng.network.clientbound.RecipeDefinitionManifestPacket;
import com.circulation.prototype_eng.network.clientbound.ResearchViewPacket;
import com.circulation.prototype_eng.network.clientbound.StructureCatalogPacket;
import com.circulation.prototype_eng.research.reward.RewardItemEntity;
import com.circulation.prototype_eng.storage.HatchConfigurationSnapshot;
import com.circulation.prototype_eng.structure.tool.effect.ConstructionEffectPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.client.renderer.entity.RenderEntityItem;
import net.minecraft.client.resources.IReloadableResourceManager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.network.NetworkManager;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.world.World;
import net.minecraftforge.client.ClientCommandHandler;
import net.minecraftforge.client.event.ModelBakeEvent;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.client.registry.RenderingRegistry;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.function.Consumer;

@SuppressWarnings("resource") // Proxy retains the client manager; connection/world hooks retire its attachment leases.
public class ClientProxy extends CommonProxy {
    private ModelBuildCache modelBuilds;
    private ModelClientThread modelBuildThread;
    private World modelBuildWorld;
    private MachineModelRenderState modelRenderState;
    private AutoCloseable modelRenderListener;
    private MachineRenderOptions modelRenderOptions = MachineRenderOptions.defaults();
    private ClientStructureCatalog structures;
    private ClientHatchConfigurations hatchConfigurations;
    private ClientRecipeDefinitions recipeDefinitions;
    private StructurePreviews previews;
    private WorldProjectionManager projectionManager;
    private MachineRenderBindings renderBindings;
    private ClientMachineRenderSnapshots renderSnapshots;

    private static void modelCleanup(Runnable... actions) {
        Throwable failure = null;
        for (var action : actions)
            try {
                action.run();
            } catch (RuntimeException | Error cleanup) {
                if (failure == null) failure = cleanup;
                else if (failure != cleanup) failure.addSuppressed(cleanup);
            }
        if (failure instanceof Error error) throw error;
        if (failure instanceof RuntimeException exception) throw exception;
    }

    private static Minecraft packetOwner() {
        var minecraft = Minecraft.getMinecraft();
        if (!minecraft.isCallingFromMinecraftThread())
            throw new IllegalStateException("Clientbound handling requires the client owner");
        return minecraft;
    }

    @Override
    public EntityPlayer customPacketPlayer() {
        return Objects.requireNonNull(Minecraft.getMinecraft().player, "Client player");
    }

    public StructurePreviews previews() {
        var catalog = structures();
        if (previews == null || previews.closed()) {
            if (projectionManager != null) projectionManager.close();
            previews = new StructurePreviews(catalog);
            projectionManager = new WorldProjectionManager(previews, catalog);
            MinecraftForge.EVENT_BUS.register(projectionManager);
        }
        return previews;
    }

    public ClientStructureCatalog structures() {
        if (!Minecraft.getMinecraft().isCallingFromMinecraftThread())
            throw new IllegalStateException("Structure view requires the client thread");
        if (structures == null) structures = new ClientStructureCatalog();
        return structures;
    }

    /**
     * Concrete owned CPU model service, shared by the following runtime and preview consumers.
     */
    public ModelBuildCache modelBuilds() {
        structures();
        var minecraft = Minecraft.getMinecraft();
        if (modelBuilds != null && modelBuildWorld != minecraft.world) retireModelBuilds();
        if (modelBuilds == null) {
            if (modelBuildThread == null) modelBuildThread = ModelClientThread.minecraft();
            var owner = modelBuildThread;
            var assets = new ModelAssets(owner, minecraft.getResourceManager(), minecraft.gameDir.toPath().resolve("resources"));
            modelBuilds = new ModelBuildCache(owner, assets,
                new ModelBuildExecutor(modelRenderOptions.workers(), modelRenderOptions.fixedThreads()),
                new ModelBufferPool(), new DirectVertexBufferPool(), new ReusableModelVboUploader(owner), modelRenderOptions.mappedOutput());
            modelBuildWorld = minecraft.world;
        }
        return modelBuilds;
    }

    private void retireModelBuilds() {
        var previous = modelBuilds;
        var render = modelRenderState;
        var listener = modelRenderListener;
        modelBuilds = null;
        modelBuildWorld = null;
        modelRenderState = null;
        modelRenderListener = null;
        Throwable failure = null;
        for (var resource : new AutoCloseable[]{listener, render, previous})
            if (resource != null) try {
                resource.close();
            } catch (Exception | Error exception) {
                if (failure == null) failure = exception;
                else if (failure != exception) failure.addSuppressed(exception);
            }
        if (failure instanceof Error error) throw error;
        if (failure instanceof RuntimeException exception) throw exception;
        if (failure != null) throw new IllegalStateException(failure);
    }

    public MachineRenderOptions modelRenderOptions() {
        structures();
        return modelRenderOptions;
    }

    @SuppressWarnings("unused")
    // Addons configure the concrete renderer before registration or change its owned service at runtime.
    public void modelRenderOptions(MachineRenderOptions options) {
        structures();
        if (modelRenderOptions.equals(options)) return;
        modelRenderOptions = options;
        retireModelBuilds();
    }

    public MachineModelRenderState modelRenderState() {
        var cache = modelBuilds();
        if (modelRenderState == null) {
            modelRenderState = new MachineModelRenderState(cache, modelRenderOptions);
            modelRenderListener = renderSnapshots().onInvalidated(modelRenderState::invalidateViews);
        }
        return modelRenderState;
    }

    public void flushMachineModels() {
        if (modelRenderState != null) modelRenderState.flush();
    }

    @Override
    public AxisAlignedBB controllerRenderBounds(MachineControllerBlockEntity tile) {
        var owned = MachineControllerRenderer.ownedBounds(tile);
        if (owned != null) return owned;
        if (modelRenderState != null) return modelRenderState.bounds(tile);
        if (renderSnapshots != null) {
            var view = renderSnapshots.view(tile.getWorld(), tile, tile.getPos());
            if (view != null) {
                var bounds = view.snapshot().bounds();
                return new AxisAlignedBB(bounds.min(), bounds.max().add(1, 1, 1));
            }
        }
        return super.controllerRenderBounds(tile);
    }

    @SubscribeEvent
    public void flushMachineModels(RenderWorldLastEvent event) {
        MachineModelBloom.clear();
    }

    @SubscribeEvent
    public void machineModelFrame(TickEvent.RenderTickEvent event) {
        MachineModelBloom.clear();
    }

    public MachineRenderBindings renderBindings() {
        structures();
        if (renderBindings == null) renderBindings = new MachineRenderBindings();
        return renderBindings;
    }

    public ClientMachineRenderSnapshots renderSnapshots() {
        structures();
        if (renderSnapshots == null) renderSnapshots = new ClientMachineRenderSnapshots(structures(), renderBindings());
        return renderSnapshots;
    }

    @Override
    public void postInit() {
        super.postInit();
        MinecraftForge.EVENT_BUS.post(new MachineRenderRegistrationEvent(renderBindings()));
    }

    @Override
    public boolean controllerDisplayConnectionCurrent(MachineControllerBlockEntity tile, @Nullable NetworkManager manager) {
        var minecraft = Minecraft.getMinecraft();
        if (!minecraft.isCallingFromMinecraftThread())
            throw new IllegalStateException("Controller display requires the client owner");
        var handler = minecraft.getConnection();
        return handler != null && minecraft.world != null && tile.getWorld() == minecraft.world &&
            (manager == null || handler.getNetworkManager() == manager) && handler.getNetworkManager().isChannelOpen() &&
            structures().connectedTo(handler.getNetworkManager());
    }

    @Override
    @SuppressWarnings("DataFlowIssue") // The preceding owner-thread connection check requires a live handler.
    public @Nullable Object controllerDataConnection(MachineControllerBlockEntity tile, @Nullable NetworkManager manager) {
        if (!controllerDisplayConnectionCurrent(tile, manager)) return null;
        return Minecraft.getMinecraft().getConnection().getNetworkManager();
    }

    @Override
    public void receiveControllerRender(MachineControllerBlockEntity tile, @Nullable NetworkManager manager,
                                        ControllerRenderChunks.Part part, Consumer<MachineRenderSnapshot> installed) {
        if (!controllerDisplayConnectionCurrent(tile, manager)) return;
        var owner = attachRenderOwner(tile, part.display().type(), installed);
        renderSnapshots().receive(owner, part);
    }

    @Override
    public void receiveControllerDisplay(MachineControllerBlockEntity tile, @Nullable NetworkManager manager,
                                         ControllerDisplayData display,
                                         Consumer<MachineRenderSnapshot> installed) {
        if (controllerDisplayConnectionCurrent(tile, manager))
            renderSnapshots().withdraw(attachRenderOwner(tile, display.type(), installed), display);
    }

    @SuppressWarnings("DataFlowIssue") // Both callers first accept the same live owner-thread connection.
    private ClientMachineRenderSnapshots.Owner attachRenderOwner(MachineControllerBlockEntity tile,
                                                                 ResourceLocation type,
                                                                 Consumer<MachineRenderSnapshot> installed) {
        var minecraft = Minecraft.getMinecraft();
        var connection = minecraft.getConnection().getNetworkManager();
        var world = tile.getWorld();
        var position = tile.getPos().toImmutable();
        return renderSnapshots().attach(world, tile, connection, position, type,
            () -> minecraft.world == world && tile.getWorld() == world && !tile.isInvalid() && position.equals(tile.getPos()) &&
                world.isBlockLoaded(position, false) && world.getTileEntity(position) == tile &&
                world.getBlockState(position).getBlock() instanceof MachineControllerBlockHost host && host.type().id().equals(type), installed);
    }

    @Override
    public void releaseControllerRender(MachineControllerBlockEntity tile) {
        structures();
        if (renderSnapshots != null) renderSnapshots.release(tile.getWorld(), tile, tile.getPos());
    }

    @Override
    public @Nullable MachineRenderSnapshot currentControllerRender(MachineControllerBlockEntity tile) {
        if (!controllerDisplayConnectionCurrent(tile, null) || renderSnapshots == null) return null;
        var view = renderSnapshots.view(tile.getWorld(), tile, tile.getPos());
        return view == null ? null : view.snapshot();
    }

    @SubscribeEvent
    public void renderWorldUnloaded(WorldEvent.Unload event) {
        if (!event.getWorld().isRemote) return;
        var world = event.getWorld();
        var originalBuilds = modelBuildWorld == world ? modelBuilds : null;
        Minecraft.getMinecraft().addScheduledTask(() -> modelCleanup(() -> {
                if (originalBuilds != null && modelBuilds == originalBuilds) retireModelBuilds();
            },
            () -> {
                if (renderSnapshots != null) renderSnapshots.unloadWorld(world);
            }));
    }

    @SubscribeEvent
    public void renderTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        modelCleanup(() -> {
                if (modelRenderState != null) modelRenderState.tick();
            },
            () -> {
                if (modelBuildThread != null) modelBuildThread.drain();
            },
            () -> {
                if (renderSnapshots != null) renderSnapshots.tick();
            },
            () -> {
                if (recipeDefinitions != null) recipeDefinitions.tick();
            });
    }

    private ClientHatchConfigurations hatchConfigurations() {
        if (!Minecraft.getMinecraft().isCallingFromMinecraftThread())
            throw new IllegalStateException("Hatch tooltip requires client owner");
        if (hatchConfigurations == null) hatchConfigurations = new ClientHatchConfigurations();
        return hatchConfigurations;
    }

    public @Nullable HatchConfigurationSnapshot hatchConfiguration() {
        var handler = Minecraft.getMinecraft().getConnection();
        if (handler == null) return null;
        var display = hatchConfigurations();
        return display.connectedTo(handler.getNetworkManager()) ? display.view() : null;
    }

    public ClientRecipeDefinitions recipeDefinitions() {
        if (!Minecraft.getMinecraft().isCallingFromMinecraftThread())
            throw new IllegalStateException("Recipe definitions require client owner");
        if (recipeDefinitions == null)
            recipeDefinitions = new ClientRecipeDefinitions(ClientRecipeDeclarations.INSTANCE,
                new ClientRecipeDefinitions.Renderer() {
                    @Override
                    public ClientRecipeDefinitions.ApplyResult apply(ClientRecipeDeclarations.Declaration declaration) {
                        if (!Loader.isModLoaded("jei"))
                            return new ClientRecipeDefinitions.ApplyResult(false, "HEI is not loaded");
                        var result = PrototypeJeiPlugin.applyDefinitions(declaration.snapshot(), declaration.displays());
                        return new ClientRecipeDefinitions.ApplyResult(result.ready(), result.reason());
                    }

                    @Override
                    public void withdraw(String reason) {
                        if (Loader.isModLoaded("jei")) PrototypeJeiPlugin.withdrawDefinitions(reason);
                    }

                    @Override
                    public ClientRecipeDefinitions.ApplyResult showLocalStatic() {
                        if (!Loader.isModLoaded("jei"))
                            return new ClientRecipeDefinitions.ApplyResult(false, "HEI is not loaded");
                        var result = PrototypeJeiPlugin.showLocalStaticDefinitions();
                        return new ClientRecipeDefinitions.ApplyResult(result.ready(), result.reason());
                    }
                });
        return recipeDefinitions;
    }

    @Override
    public void receiveRecipeDefinitions(RecipeDefinitionManifestPacket packet, Object connection) {
        var minecraft = packetOwner();
        if (!(connection instanceof NetHandlerPlayClient handler) || minecraft.getConnection() != handler) return;
        try {
            recipeDefinitions().receive(handler.getNetworkManager(), packet);
        } catch (RuntimeException failure) {
            PrototypeEngineering.LOGGER.error("Cannot apply authoritative recipe declaration manifest", failure);
        }
    }

    @Override
    public void receiveHatchConfiguration(HatchConfigurationPacket packet, Object connection) {
        var minecraft = packetOwner();
        if (!(connection instanceof NetHandlerPlayClient handler) || minecraft.getConnection() != handler) return;
        try {
            hatchConfigurations().receive(handler.getNetworkManager(), packet);
        } catch (RuntimeException invalid) {
            PrototypeEngineering.LOGGER.error("Cannot install authoritative hatch configuration", invalid);
        }
    }

    @Override
    public void receiveStructureCatalog(StructureCatalogPacket packet, Object connection) {
        var minecraft = packetOwner();
        if (!(connection instanceof NetHandlerPlayClient handler) || minecraft.getConnection() != handler) return;
        try {
            structures().receive(handler.getNetworkManager(), packet);
        } catch (RuntimeException failure) {
            PrototypeEngineering.LOGGER.error("Cannot install authoritative structure catalog", failure);
        }
    }

    @Override
    public void receiveConstructionEffect(ConstructionEffectPayload payload, Object connection) {
        var minecraft = packetOwner();
        if (!(connection instanceof NetHandlerPlayClient handler) || minecraft.getConnection() != handler
            || minecraft.world == null || minecraft.world.provider.getDimension() != payload.dimension()) return;
        try {
            ConstructionEffectRenderer.INSTANCE.receive(minecraft, payload);
        } catch (RuntimeException failure) {
            PrototypeEngineering.LOGGER.error("Cannot install construction effect for task {}", payload.taskId(), failure);
        }
    }

    @Override
    public void receiveResearchView(ResearchViewPacket packet, Object connection) {
        var minecraft = packetOwner();
        if (!(connection instanceof NetHandlerPlayClient handler) || minecraft.getConnection() != handler) return;
        try {
            if (packet.kind() == ResearchViewPacket.CATALOG)
                ClientResearchCatalog.receive(handler.getNetworkManager(), packet.part());
            else if (minecraft.player != null && minecraft.player.openContainer instanceof ContainerResearchOverview overview)
                overview.receive(packet);
        } catch (RuntimeException failure) {
            PrototypeEngineering.LOGGER.error("Cannot install authoritative research view", failure);
        }
    }

    @SubscribeEvent
    public void connected(FMLNetworkEvent.ClientConnectedToServerEvent event) {
        Minecraft.getMinecraft().addScheduledTask(() -> {
            var current = Minecraft.getMinecraft().getConnection();
            if (event.getManager().isChannelOpen() && (current == null || current.getNetworkManager() == event.getManager())) {
                structures().connected(event.getManager());
                hatchConfigurations().connected(event.getManager());
                recipeDefinitions().connected(event.getManager());
            }
        });
    }

    @SubscribeEvent
    public void disconnected(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
        Minecraft.getMinecraft().addScheduledTask(() -> modelCleanup(() -> {
                if (structures().connectedTo(event.getManager())) retireModelBuilds();
            },
            () -> structures().disconnected(event.getManager()),
            () -> hatchConfigurations().disconnected(event.getManager()),
            () -> ClientResearchCatalog.disconnect(event.getManager()),
            () -> recipeDefinitions().disconnected(event.getManager())));

    }

    @Override
    public void preInit(FMLPreInitializationEvent event) {
        super.preInit(event);
        if (Loader.isModLoaded("botania")) BotaniaClientIntegration.registerRendering();
        if (Loader.isModLoaded("thaumcraft")) ThaumcraftClientIntegration.registerRendering();
        if (Loader.isModLoaded("mekanism") && !Loader.isModLoaded("mekeng"))
            MekanismClientIntegration.registerRendering();
        ClientResearchContents.configure(event.getModConfigurationDirectory().toPath());
        if (Loader.isModLoaded("ctm")) HatchBloomMetadata.register();
        RenderingRegistry.registerEntityRenderingHandler(RewardItemEntity.class,
            manager -> new RenderEntityItem(manager, Minecraft.getMinecraft().getRenderItem()));
        if (Loader.isModLoaded("jei")) PrototypeJeiPlugin.configureDefinitions(() -> {
            var local = recipeDefinitions().resolved();
            return local == null ? null : new PrototypeJeiPlugin.Definitions(local.snapshot(), local.displays());
        }, () -> recipeDefinitions().runtimeReady(), () -> recipeDefinitions().runtimeUnavailable());
        new BasicMachineControllerRenderer().register();
        MinecraftForge.EVENT_BUS.register(this);
        MinecraftForge.EVENT_BUS.register(PreviewGuiResources.INSTANCE);
        MinecraftForge.EVENT_BUS.register(PreviewEmbeddedInput.INSTANCE);
        MinecraftForge.EVENT_BUS.register(ProjectionInteractions.INSTANCE);
        MinecraftForge.EVENT_BUS.register(ConstructionEffectRenderer.INSTANCE);
        MinecraftForge.EVENT_BUS.register(PreviewClientOpenQueue.INSTANCE);
        ProjectionInteractions.INSTANCE.registerKeys();
        var command = new PEClientCommand();
        ClientCommandHandler.instance.registerCommand(command);
        MinecraftForge.EVENT_BUS.register(command);
        if (Minecraft.getMinecraft().getResourceManager() instanceof IReloadableResourceManager previewResources)
            previewResources.registerReloadListener(PreviewGuiResources.INSTANCE);
        if (Minecraft.getMinecraft().getResourceManager() instanceof IReloadableResourceManager resources)
            resources.registerReloadListener(_ -> {
                ClientResearchContents.clear();
                retireModelBuilds();
                if (renderSnapshots != null) renderSnapshots.invalidateResources();
                if (projectionManager != null) projectionManager.invalidateResources();
                ConstructionEffectRenderer.INSTANCE.invalidateResources();
                recipeDefinitions().resourcesReloaded();
            });
    }

    @SubscribeEvent
    @SuppressWarnings("DataFlowIssue") // ModelRegistryEvent runs after every listed hatch is registered.
    public void registerModels(ModelRegistryEvent event) {
        var BLOCKS = HatchBlocks.all();
        var size = BLOCKS.size();
        for (var i = 0; i < size; i++) {
            var block = BLOCKS.get(i);
            ModelLoader.setCustomModelResourceLocation(Item.getItemFromBlock(block), 0,
                new ModelResourceLocation(block.getRegistryName(), "inventory"));
        }
        if (Loader.isModLoaded("astralsorcery")) {
            for (var block : AstralIntegration.hatches()) {
                ModelLoader.setCustomModelResourceLocation(Item.getItemFromBlock(block), 0,
                    new ModelResourceLocation(block.getRegistryName(), "inventory"));
            }
        }
        MachineControllerModels.registerModels();
        OrientationToolModels.registerModels();
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public void bakeControllerModels(ModelBakeEvent event) {
        MachineControllerModels.bakeModels(event);
    }

    @Override
    public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        return switch (getServerGuiElement(id, player, world, x, y, z)) {
            case ContainerResearchOverview overview -> new GuiResearchOverview(overview, player.inventory);
            case ContainerBuilderUpgrades upgrades -> new GuiBuilderUpgrades(upgrades, player.inventory);
            case ContainerStructureTool tool -> tool.builder()
                ? new GuiBuilderInstrument(tool, player.inventory)
                : new GuiScannerInstrument(tool, player.inventory);
            case ContainerMEPatternAssembly pattern -> new GuiMEPatternAssembly(pattern, player.inventory);
            case ContainerMEResourceHatch me -> new GuiMEResourceHatch(me, player.inventory);
            case ContainerParallelController parallel -> new GuiParallelController(parallel, player.inventory);
            case ContainerResourceHatch resource -> new GuiResourceHatch(resource, player.inventory);
            case ContainerEnergyHatch energy -> new GuiEnergyHatch(energy, player.inventory);
            case ContainerLifeEssenceHatch essence -> new GuiLifeEssenceHatch(essence, player.inventory);
            case ContainerStarlightHatch astral -> new GuiStarlightHatch(astral, player.inventory);
            case AEBaseContainer container when container.getTarget() instanceof MachineControllerHost machine ->
                MachineScreenRegistry.create(machine.type().id(), container, player.inventory);
            case null, default -> null;
        };
    }
}
