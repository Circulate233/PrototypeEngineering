package com.circulation.prototype_eng.proxy;

import net.minecraft.util.EnumHand;
import com.circulation.prototype_eng.api.structure.json.StructureResolution;
import java.io.IOException;
import com.circulation.prototype_eng.api.resource.ResourceCompiler;
import com.circulation.prototype_eng.network.BuilderTaskTransferPacket;

import com.circulation.prototype_eng.ControllerConfig;
import com.circulation.prototype_eng.HatchConfig;
import com.circulation.prototype_eng.MEAssemblyConfig;
import com.circulation.prototype_eng.OrientationToolConfig;
import com.circulation.prototype_eng.ParallelControllerConfig;
import com.circulation.prototype_eng.PrototypeEngineering;
import com.circulation.prototype_eng.Tags;
import com.circulation.prototype_eng.api.gui.EnergyHatchGuiHost;
import com.circulation.prototype_eng.api.gui.MachineGuiRegistry;
import com.circulation.prototype_eng.api.gui.ParallelControllerGuiHost;
import com.circulation.prototype_eng.api.gui.ResearchGuiAccess;
import com.circulation.prototype_eng.api.gui.ResourceHatchGuiHost;
import com.circulation.prototype_eng.api.machine.MachineControllerHost;
import com.circulation.prototype_eng.api.machine.MachineRuntimeRegistrationEvent;
import com.circulation.prototype_eng.api.machine.MachineTypeRegistry;
import com.circulation.prototype_eng.api.machine.render.MachineRenderSnapshot;
import com.circulation.prototype_eng.api.network.recipe.NetworkRecipeExtensions;
import com.circulation.prototype_eng.api.network.resource.NetworkComputerComponentRegistrationEvent;
import com.circulation.prototype_eng.api.network.resource.NetworkComputerComponentRegistry;
import com.circulation.prototype_eng.api.recipe.RecipeDeclarationRegistrationEvent;
import com.circulation.prototype_eng.api.recipe.RecipeDeclarations;
import com.circulation.prototype_eng.api.recipe.RecipeRegistrationEvent;
import com.circulation.prototype_eng.api.recipe.RecipeRegistry;
import com.circulation.prototype_eng.api.research.ResearchRegistrationEvent;
import com.circulation.prototype_eng.api.research.ResearchRegistry;
import com.circulation.prototype_eng.api.research.ResearchServerConfiguration;
import com.circulation.prototype_eng.api.research.ResearchServerConfigurationEvent;
import com.circulation.prototype_eng.api.research.content.ResearchContentResources;
import com.circulation.prototype_eng.api.research.download.ResearchItemDownloadRegistrationEvent;
import com.circulation.prototype_eng.api.research.download.ResearchItemDownloadRegistry;
import com.circulation.prototype_eng.api.research.download.ResearchItemImportRegistry;
import com.circulation.prototype_eng.api.research.reward.RewardPresentationRegistrationEvent;
import com.circulation.prototype_eng.api.research.reward.RewardPresentationRegistry;
import com.circulation.prototype_eng.api.resource.ModResourceRegistrationEvent;
import com.circulation.prototype_eng.api.resource.ModResources;
import com.circulation.prototype_eng.api.structure.StructureCatalog;
import com.circulation.prototype_eng.api.structure.StructureConstructionRegistrationEvent;
import com.circulation.prototype_eng.api.structure.StructureConstructionRegistry;
import com.circulation.prototype_eng.api.structure.json.StructurePredicateRegistrationEvent;
import com.circulation.prototype_eng.api.structure.json.StructurePredicateRegistry;
import com.circulation.prototype_eng.api.sync.PacketRegistrationEvent;
import com.circulation.prototype_eng.api.sync.PacketRegistry;
import com.circulation.prototype_eng.command.PECommand;
import com.circulation.prototype_eng.container.ContainerBuilderUpgrades;
import com.circulation.prototype_eng.container.ContainerEnergyHatch;
import com.circulation.prototype_eng.container.ContainerMEPatternAssembly;
import com.circulation.prototype_eng.container.ContainerMEResourceHatch;
import com.circulation.prototype_eng.container.ContainerParallelController;
import com.circulation.prototype_eng.container.ContainerResourceHatch;
import com.circulation.prototype_eng.container.ContainerStructureTool;
import com.circulation.prototype_eng.energy.EnergyCompatibility;
import com.circulation.prototype_eng.integration.appflux.AppliedFluxIntegration;
import com.circulation.prototype_eng.integration.astralsorcery.AstralIntegration;
import com.circulation.prototype_eng.integration.astralsorcery.ContainerStarlightHatch;
import com.circulation.prototype_eng.integration.astralsorcery.StarlightPort;
import com.circulation.prototype_eng.integration.bloodmagic.BloodMagicHatchTile;
import com.circulation.prototype_eng.integration.bloodmagic.BloodMagicNetworks;
import com.circulation.prototype_eng.integration.bloodmagic.ContainerLifeEssenceHatch;
import com.circulation.prototype_eng.integration.botania.BotaniaIntegration;
import com.circulation.prototype_eng.integration.mekanism.MekanismIntegration;
import com.circulation.prototype_eng.integration.thaumcraft.ThaumcraftIntegration;
import com.circulation.prototype_eng.integration.top.TopIntegration;
import com.circulation.prototype_eng.machine.ControllerDisplayData;
import com.circulation.prototype_eng.machine.MachineControllerBlockEntity;
import com.circulation.prototype_eng.machine.ServerMachineIdentities;
import com.circulation.prototype_eng.machine.ServerNetworkRuntime;
import com.circulation.prototype_eng.machine.render.ControllerRenderChunks;
import com.circulation.prototype_eng.network.InitNetwork;
import com.circulation.prototype_eng.network.clientbound.HatchConfigurationPacket;
import com.circulation.prototype_eng.network.clientbound.ResearchViewPacket;
import com.circulation.prototype_eng.recipe.ServerRecipeDefinitions;
import com.circulation.prototype_eng.research.ServerResearch;
import com.circulation.prototype_eng.scheduler.SchedulerConfig;
import com.circulation.prototype_eng.scheduler.ServerTaskSchedulers;
import com.circulation.prototype_eng.storage.HatchCapabilityRegistration;
import com.circulation.prototype_eng.storage.MEPatternAssemblyBlockEntity;
import com.circulation.prototype_eng.storage.MEPatternMirrorLinks;
import com.circulation.prototype_eng.storage.MEResourceHatchBlockEntity;
import com.circulation.prototype_eng.storage.ServerHatchConfigurations;
import com.circulation.prototype_eng.structure.json.BuiltinStructurePredicates;
import com.circulation.prototype_eng.structure.json.StructureJsonLoader;
import com.circulation.prototype_eng.structure.reload.ServerStructureReloads;
import com.circulation.prototype_eng.structure.tool.ConstructionConfig;
import com.circulation.prototype_eng.structure.tool.StructureBuildTasks;
import com.circulation.prototype_eng.structure.tool.effect.ConstructionEffectPayload;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.network.NetworkManager;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.event.FMLServerAboutToStartEvent;
import net.minecraftforge.fml.common.event.FMLServerStartingEvent;
import net.minecraftforge.fml.common.network.IGuiHandler;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;
import java.util.function.Consumer;

/**
 * Shared lifecycle for dedicated and integrated servers, inherited by the client proxy.
 */
public class CommonProxy implements IGuiHandler {
    private StructureJsonLoader structureData = StructureJsonLoader.empty();
    private Path structureDirectory;
    private Path configRoot;
    private StructureCatalog javaStructures;
    private StructurePredicateRegistry structureFactories;
    private ModResources modResources = ModResources.EMPTY;

    public AxisAlignedBB controllerRenderBounds(MachineControllerBlockEntity tile) {
        return new AxisAlignedBB(tile.getPos());
    }

    public void requestBuilderTask(ContainerStructureTool container) {
        throw new IllegalStateException("Builder task request requires the client");
    }

    public void quickBuilderUse(EntityPlayer player, EnumHand hand, @Nullable BlockPos position, boolean task) {
        throw new IllegalStateException("Quick builder interaction requires the client");
    }


    public void preInit(FMLPreInitializationEvent event) {
        configRoot = event.getModConfigurationDirectory().toPath();
        EnergyCompatibility.registerCirculationFlowNetworks();
        if (Loader.isModLoaded("botania")) BotaniaIntegration.preInit(event.getModConfigurationDirectory());
        if (Loader.isModLoaded("thaumcraft")) ThaumcraftIntegration.preInit(event.getModConfigurationDirectory());
        if (Loader.isModLoaded("astralsorcery")) AstralIntegration.registerNetworkProviders();
        if (Loader.isModLoaded("mekanism") && !Loader.isModLoaded("mekeng")) MekanismIntegration.registerStorage();
        HatchConfig.load(event.getModConfigurationDirectory());
        ControllerConfig.load(event.getModConfigurationDirectory());
        MEAssemblyConfig.load(event.getModConfigurationDirectory());
        ParallelControllerConfig.load(event.getModConfigurationDirectory());
        SchedulerConfig.load(event.getModConfigurationDirectory());
        OrientationToolConfig.load(event.getModConfigurationDirectory());
        ConstructionConfig.load(event.getModConfigurationDirectory());
        structureDirectory = configRoot.resolve(Tags.MOD_ID).resolve("structures");
        structureData = StructureJsonLoader.readDirectory(structureDirectory);
        InitNetwork.init();
        HatchCapabilityRegistration.register();
        NetworkRegistry.INSTANCE.registerGuiHandler(PrototypeEngineering.instance, this);
        PrototypeEngineering.LOGGER.info("Loading {} {}", Tags.MOD_NAME, Tags.VERSION);
    }

    public void postInit() {
        EnergyCompatibility.register();
        if (Loader.isModLoaded("botania")) BotaniaIntegration.postInit();
        if (Loader.isModLoaded("thaumcraft")) ThaumcraftIntegration.postInit();
        if (Loader.isModLoaded("appflux")) AppliedFluxIntegration.register();
        if (Loader.isModLoaded("mekanism") && !Loader.isModLoaded("mekeng")) MekanismIntegration.registerTransfer();
        var resourceEvent = new ModResourceRegistrationEvent();
        MinecraftForge.EVENT_BUS.post(resourceEvent);
        modResources = resourceEvent.resources();
        ResearchContentResources.configure(modResources);
        MinecraftForge.EVENT_BUS.post(new NetworkComputerComponentRegistrationEvent(NetworkComputerComponentRegistry.INSTANCE));
        NetworkComputerComponentRegistry.INSTANCE.freeze();
        MinecraftForge.EVENT_BUS.post(new RewardPresentationRegistrationEvent(RewardPresentationRegistry.INSTANCE));
        RewardPresentationRegistry.INSTANCE.freeze();
        MinecraftForge.EVENT_BUS.post(new ResearchRegistrationEvent(ResearchRegistry.INSTANCE));
        ResearchRegistry.INSTANCE.freeze();
        MinecraftForge.EVENT_BUS.post(new ResearchItemDownloadRegistrationEvent(ResearchItemDownloadRegistry.INSTANCE));
        ResearchItemDownloadRegistry.INSTANCE.freeze(ResearchRegistry.INSTANCE);
        ResearchItemImportRegistry.INSTANCE.freeze(ResearchRegistry.INSTANCE);
        MinecraftForge.EVENT_BUS.post(new ResearchServerConfigurationEvent(ResearchServerConfiguration.INSTANCE));
        ResearchServerConfiguration.INSTANCE.freeze();
        RecipeRegistry.INSTANCE.batchProcessCodecs(() ->
            MinecraftForge.EVENT_BUS.post(new RecipeRegistrationEvent(RecipeRegistry.INSTANCE, NetworkRecipeExtensions.INSTANCE)));
        RecipeRegistry.INSTANCE.freeze(MachineTypeRegistry.INSTANCE.types());
        NetworkRecipeExtensions.INSTANCE.publish(RecipeRegistry.INSTANCE.snapshot(), ResearchRegistry.INSTANCE);
        MinecraftForge.EVENT_BUS.post(new RecipeDeclarationRegistrationEvent(RecipeDeclarations.INSTANCE, RecipeRegistry.INSTANCE.snapshot()));
        var structurePredicates = new StructurePredicateRegistry();
        BuiltinStructurePredicates.register(structurePredicates);
        MinecraftForge.EVENT_BUS.post(new StructurePredicateRegistrationEvent(structurePredicates));
        structurePredicates.freeze();
        var machines = new MachineRuntimeRegistrationEvent(MachineTypeRegistry.INSTANCE);
        try (var scope = StructureResolution.open(machines.blocks())) {
            MinecraftForge.EVENT_BUS.post(machines);
            javaStructures = machines.structureDefinitions();
            structureFactories = structurePredicates;
            var structures = structureData.withResources(modResources).resolve(javaStructures, structurePredicates, machines.blocks());
            MachineTypeRegistry.INSTANCE.resolveRuntime(structures, machines.assemblies());
        }
        MinecraftForge.EVENT_BUS.post(new StructureConstructionRegistrationEvent());
        StructureConstructionRegistry.INSTANCE.freeze(MachineTypeRegistry.INSTANCE.structureCatalog());
        TopIntegration.registerExtensions();
        MinecraftForge.EVENT_BUS.post(new PacketRegistrationEvent(
            PacketRegistry.INSTANCE));
        PacketRegistry.INSTANCE.freeze();
    }

    public int compileResources(Path output) throws IOException {
        return ResourceCompiler.export(configRoot, modResources, output);
    }

    public final void serverAboutToStart(FMLServerAboutToStartEvent event) {
        ServerTaskSchedulers.start(event.getServer());
        try {
            ServerRecipeDefinitions.start(event.getServer());
            ServerHatchConfigurations.start(event.getServer());
            ServerMachineIdentities.start(event.getServer());
            ServerNetworkRuntime.start(event.getServer());
            ServerStructureReloads.start(event.getServer(), structureDirectory, javaStructures, structureFactories, modResources);
        } catch (RuntimeException | Error failure) {
            try {
                ServerRecipeDefinitions.stopping();
                ServerTaskSchedulers.stop();
                ServerRecipeDefinitions.stop();
                ServerHatchConfigurations.stop();
                ServerStructureReloads.stop();
                ServerNetworkRuntime.stop();
                ServerMachineIdentities.stop();
            } catch (RuntimeException | Error cleanup) {
                if (cleanup != failure) {
                    failure.addSuppressed(cleanup);
                }
            }
            throw failure;
        }
    }

    public EntityPlayer customPacketPlayer() {
        throw new IllegalStateException("Client packet player requested on a dedicated server");
    }

    public final void serverStarting(FMLServerStartingEvent event) {
        ServerResearch.start(event.getServer(), configRoot);
        event.registerServerCommand(new PECommand());
    }

    public final void serverStopping() {
        try {
            BuilderTaskTransferPacket.clear();
            StructureBuildTasks.stop();
            ServerRecipeDefinitions.stopping();
            ServerResearch.stop();
        } finally {
            // The next native stopServer save uses chunk dirty, even at the autosave's same world time.
            ServerTaskSchedulers.markControllerDataDirty();
        }
    }

    public final void serverStopped() {
        ServerRecipeDefinitions.stopping();
        ServerTaskSchedulers.stop();
        ServerRecipeDefinitions.stop();
        ServerHatchConfigurations.stop();
        ServerStructureReloads.stop();
        ServerResearch.stop();
        ServerNetworkRuntime.stop();
        ServerMachineIdentities.stop();
        MEPatternMirrorLinks.stop();
        if (Loader.isModLoaded("bloodmagic")) BloodMagicNetworks.clear();
    }

    /**
     * AE dispatch invokes the client override on its owner; common class loads no client API.
     */
    public void receiveHatchConfiguration(HatchConfigurationPacket packet, Object connection) {
        throw new IllegalStateException("Server proxy cannot receive client hatch display configuration");
    }



    public void receiveConstructionEffect(ConstructionEffectPayload payload, Object connection) {
        throw new IllegalStateException("Server proxy cannot receive a client construction effect");
    }

    public void receiveResearchView(ResearchViewPacket packet, Object connection) {
        throw new IllegalStateException("Server proxy cannot receive a client research view");
    }

    public boolean controllerDisplayConnectionCurrent(MachineControllerBlockEntity tile, @Nullable NetworkManager manager) {
        return false;
    }

    public @Nullable Object controllerDataConnection(MachineControllerBlockEntity tile, @Nullable NetworkManager manager) {
        return null;
    }

    public void receiveControllerRender(MachineControllerBlockEntity tile, @Nullable NetworkManager manager,
                                        ControllerRenderChunks.Part part, Consumer<MachineRenderSnapshot> installed) {
        throw new IllegalStateException("Server proxy cannot receive client controller render state");
    }

    public void releaseControllerRender(MachineControllerBlockEntity tile) {
    }

    public void receiveControllerDisplay(MachineControllerBlockEntity tile, @Nullable NetworkManager manager,
                                         ControllerDisplayData display,
                                         Consumer<MachineRenderSnapshot> installed) {
    }

    public @Nullable MachineRenderSnapshot currentControllerRender(MachineControllerBlockEntity tile) {
        return null;
    }

    @Override
    public Object getServerGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        if (id == ResearchGuiAccess.PLAYER_GUI || id == ResearchGuiAccess.DATABASE_GUI || id == ResearchGuiAccess.EDITOR_GUI)
            return ResearchGuiAccess.serverElement(id, player, world, x, y, z);
        if (id == ContainerBuilderUpgrades.GUI_ID) return ContainerBuilderUpgrades.open(player.inventory, x);
        if (id == ContainerStructureTool.GUI_ID) {
            return ContainerStructureTool.open(player.inventory, x);
        }
        if (id != 0 && id != 3 && id != 4 && id != 5) return null;
        var position = new BlockPos(x, y, z);
        if (!world.isBlockLoaded(position)) return null;
        var tile = world.getTileEntity(position);
        return switch (id) {
            case 3 ->
                tile instanceof MEResourceHatchBlockEntity me ? new ContainerMEResourceHatch(player.inventory, me) : null;
            case 4 ->
                tile instanceof MEPatternAssemblyBlockEntity pattern ? new ContainerMEPatternAssembly(player.inventory, pattern) : null;
            case 5 ->
                tile instanceof ParallelControllerGuiHost parallel ? new ContainerParallelController(player.inventory, parallel) : null;
            default -> switch (tile) {
                case MachineControllerHost machine -> MachineGuiRegistry.create(player.inventory, machine);
                case ResourceHatchGuiHost resource -> new ContainerResourceHatch(player.inventory, resource);
                case EnergyHatchGuiHost energy -> new ContainerEnergyHatch(player.inventory, energy);
                case BloodMagicHatchTile blood -> ContainerLifeEssenceHatch.open(player.inventory, blood);
                case StarlightPort.Host astral -> new ContainerStarlightHatch(player.inventory, astral.starlightPort());
                case null, default -> null;
            };
        };
    }

    @Override
    public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        return null;
    }
}
