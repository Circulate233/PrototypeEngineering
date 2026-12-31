package com.circulation.prototype_eng.machine;

import ae2.api.orientation.BlockOrientation;
import ae2.helpers.externalstorage.GenericStackInv;
import com.circulation.prototype_eng.api.HatchCapabilities;
import com.circulation.prototype_eng.api.machine.ControllerInventory;
import com.circulation.prototype_eng.api.machine.MachineControllerHost;
import com.circulation.prototype_eng.api.machine.lifecycle.MachineIdentity;
import com.circulation.prototype_eng.api.machine.lifecycle.MachineLifecycle;
import com.circulation.prototype_eng.api.structure.MachineStructure;
import com.circulation.prototype_eng.api.structure.ReloadableStructureHost;
import com.circulation.prototype_eng.api.structure.StructureBounds;
import com.circulation.prototype_eng.api.structure.StructureCatalog;
import com.circulation.prototype_eng.api.structure.StructureComponentProvider;
import com.circulation.prototype_eng.api.structure.StructureConfiguration;
import com.circulation.prototype_eng.api.structure.StructureHatchBinding;
import com.circulation.prototype_eng.api.structure.StructureOperation;
import com.circulation.prototype_eng.api.structure.StructureQuery;
import com.circulation.prototype_eng.api.structure.StructureReadWindow;
import com.circulation.prototype_eng.structure.StructureRefresh;
import com.circulation.prototype_eng.structure.WorldStructureSource;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Binds an already attached server-side controller without registering a block or a scheduler.
 */
@SuppressWarnings("unused") // Public adapter for downstream controller tile entities.
public class ControllerLifecycleHost implements ReloadableStructureHost {
    private final TileEntity controller;
    private final World world;
    private final MachineIdentity identity;
    @Nullable
    private final ResourceLocation controllerBlockId;
    private final WorldStructureSource structureSource;
    private final boolean nativeWorkerBlocks;
    @Nullable
    private final UUID placementPlayer;
    @Nullable
    private StructureConfiguration configuration;

    public ControllerLifecycleHost(ResourceLocation machineType, TileEntity controller) {
        this(machineType, controller, null);
    }

    public ControllerLifecycleHost(ResourceLocation machineType, TileEntity controller, @Nullable UUID placementPlayer) {
        this(machineType, controller, placementPlayer,
            controller.getWorld().getBlockState(controller.getPos()).getBlock().getRegistryName());
    }

    /**
     * Terminal hosts may supply no block provenance after vanilla has replaced the old block.
     */
    public ControllerLifecycleHost(ResourceLocation machineType, TileEntity controller, @Nullable UUID placementPlayer,
                                   @Nullable ResourceLocation controllerBlockId) {
        this(machineType, controller, placementPlayer, controllerBlockId, false);
    }

    private ControllerLifecycleHost(ResourceLocation machineType, TileEntity controller, @Nullable UUID placementPlayer,
                                    @Nullable ResourceLocation controllerBlockId, boolean nativeWorkerBlocks) {
        this.controller = controller;
        this.placementPlayer = placementPlayer;
        world = controller.getWorld();
        identity = new MachineIdentity(machineType, world.provider.getDimension(), controller.getPos());
        this.controllerBlockId = controllerBlockId;
        structureSource = new WorldStructureSource(this);
        this.nativeWorkerBlocks = nativeWorkerBlocks;
        requireServerThread();
    }

    /**
     * Concrete entities explicitly select this native binding; public legacy hosts keep virtual reads.
     */
    public static ControllerLifecycleHost nativeHost(ResourceLocation machineType, TileEntity controller, @Nullable UUID player,
                                                     @Nullable ResourceLocation blockId) {
        return new ControllerLifecycleHost(machineType, controller, player, blockId, true);
    }

    @Override
    public GenericStackInv controllerInventory() {
        requireServerThread();
        return controller instanceof MachineControllerHost host ? host.controllerInventory() : ControllerInventory.empty();
    }

    @Override
    @Nullable
    public <T> StructureReadWindow<T> beginWorkerRead(StructureQuery<T> query, BlockPos position) {
        requireServerThread();
        return nativeWorkerBlocks ? structureSource.beginNativeWorkerRead(query, position)
            : ReloadableStructureHost.super.beginWorkerRead(query, position);
    }

    @Override
    public StructureOperation<Boolean> beginWorkerAreaRead(StructureBounds bounds) {
        return nativeWorkerBlocks ? structureSource.beginNativeAreaRead(bounds) : beginAreaRead(bounds);
    }

    @Override
    public MachineIdentity identity() {
        return identity;
    }

    @Override
    @Nullable
    public ResourceLocation controllerBlockId() {
        return controllerBlockId;
    }

    @Override
    public World world() {
        return world;
    }

    @Override
    public long sampledWorldTick() {
        return controller instanceof MachineControllerBlockEntity tile ? tile.sampledWorldTick() : Long.MIN_VALUE;
    }

    @Override
    @Nullable
    public UUID placementPlayer() {
        return placementPlayer;
    }

    /**
     * The bound server thread remains available for cleanup after controller invalidation/removal.
     */
    @Override
    public void requireServerThread() {
        if (world.isRemote || !server().isCallingFromMinecraftThread()) {
            throw new IllegalStateException("Machine lifecycle requires its owning server thread");
        }
    }

    /**
     * Starts a new configuration identity on every call, including unchanged definitions/directions.
     * The caller must first join pending machine/structure work and use {@link StructureRefresh#invalidate()}
     * to clear old bindings. Definition, orientation and owner/permission generation changes must all
     * pass through this operation; configuration identities are never recovered from saved permission.
     */
    public void configureStructure(MachineStructure definition, BlockOrientation orientation) {
        installStructureConfiguration(new StructureConfiguration(definition, orientation));
    }

    public void configureStructure(StructureCatalog catalog, MachineStructure definition, BlockOrientation orientation) {
        installStructureConfiguration(new StructureConfiguration(catalog, definition, orientation));
    }

    @Override
    public void installStructureConfiguration(@Nullable StructureConfiguration next) {
        requireServerThread();
        if (configuration != next && controller instanceof MachineControllerBlockEntity tile) {
            var machine = tile.machine();
            if (machine != null && machine.networkDevice() != null) machine.networkDevice().invalidatePublication();
        }
        configuration = next;
    }

    @Override
    public boolean structureLifecycleCurrent(MachineLifecycle lifecycle) {
        requireServerThread();
        if (!(controller instanceof MachineControllerHost current)) return false;
        var machine = current.machine();
        return machine != null && machine.lifecycle() == lifecycle && lifecycle.host() == this;
    }

    /**
     * Revokes current structure permission. The caller must first join pending machine/structure work
     * and use {@link StructureRefresh#invalidate()} to clear old bindings at its exclusive boundary.
     */
    public void revokeStructure() {
        installStructureConfiguration(null);
    }

    public final boolean nativeNetworkProof() {
        return nativeWorkerBlocks && controller instanceof MachineControllerBlockEntity;
    }

    @Override
    @Nullable
    public StructureConfiguration structureConfiguration() {
        requireServerThread();
        if (configuration == null || controller.isInvalid() || !world.isBlockLoaded(controller.getPos(), false)) {
            return null;
        }
        return configuration;
    }

    @Override
    public boolean isAreaLoaded(StructureBounds bounds) {
        return structureSource.isAreaLoaded(bounds);
    }

    @Override
    @Nullable
    public <T> T read(StructureQuery<T> query, BlockPos position) {
        return structureSource.read(query, position);
    }

    @Override
    public StructureHatchBinding hatchesAt(BlockPos position) {
        requireServerThread();
        BlockPos immutablePosition = position.toImmutable();
        if (!WorldStructureSource.isLoaded(world, immutablePosition)) {
            throw new IllegalStateException("Cannot discover hatches at an unloaded position: " + immutablePosition);
        }
        TileEntity provider = world.getTileEntity(immutablePosition);
        return new StructureHatchBinding(provider, HatchCapabilities.findResource(provider, null),
            HatchCapabilities.findEnergyInput(provider, null), HatchCapabilities.findEnergyOutput(provider, null));
    }

    @Override
    @Nullable
    public StructureComponentProvider structureComponentsAt(BlockPos position) {
        requireServerThread();
        BlockPos immutablePosition = position.toImmutable();
        if (!WorldStructureSource.isLoaded(world, immutablePosition)) {
            throw new IllegalStateException("Cannot discover structure ports at an unloaded position: " + immutablePosition);
        }
        TileEntity provider = world.getTileEntity(immutablePosition);
        return provider instanceof StructureComponentProvider ports && !provider.isInvalid() ? ports : null;
    }
}
