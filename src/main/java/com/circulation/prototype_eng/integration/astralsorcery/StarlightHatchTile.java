package com.circulation.prototype_eng.integration.astralsorcery;

import ae2.tile.AEBaseTile;
import ae2.tile.ServerTickingTile;
import com.circulation.prototype_eng.PrototypeEngineering;
import com.circulation.prototype_eng.Tags;
import hellfirepvp.astralsorcery.common.auxiliary.link.ILinkableTile;
import hellfirepvp.astralsorcery.common.constellation.IWeakConstellation;
import hellfirepvp.astralsorcery.common.constellation.distribution.ConstellationSkyHandler;
import hellfirepvp.astralsorcery.common.lib.Constellations;
import hellfirepvp.astralsorcery.common.starlight.IIndependentStarlightSource;
import hellfirepvp.astralsorcery.common.starlight.IStarlightReceiver;
import hellfirepvp.astralsorcery.common.starlight.IStarlightSource;
import hellfirepvp.astralsorcery.common.starlight.IStarlightTransmission;
import hellfirepvp.astralsorcery.common.starlight.WorldNetworkHandler;
import hellfirepvp.astralsorcery.common.starlight.network.StarlightUpdateHandler;
import hellfirepvp.astralsorcery.common.starlight.transmission.ITransmissionReceiver;
import hellfirepvp.astralsorcery.common.starlight.transmission.ITransmissionSource;
import hellfirepvp.astralsorcery.common.starlight.transmission.TransmissionNetworkHelper;
import hellfirepvp.astralsorcery.common.starlight.transmission.base.SimpleIndependentSource;
import hellfirepvp.astralsorcery.common.starlight.transmission.base.SimpleTransmissionReceiver;
import hellfirepvp.astralsorcery.common.starlight.transmission.base.SimpleTransmissionSourceNode;
import hellfirepvp.astralsorcery.common.starlight.transmission.registry.SourceClassRegistry;
import hellfirepvp.astralsorcery.common.starlight.transmission.registry.TransmissionClassRegistry;
import hellfirepvp.astralsorcery.common.util.MiscUtils;
import hellfirepvp.astralsorcery.common.util.SkyCollectionHelper;
import hellfirepvp.astralsorcery.common.util.nbt.NBTHelper;
import io.netty.buffer.ByteBuf;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.List;
import java.util.Map;

public abstract class StarlightHatchTile extends AEBaseTile implements ServerTickingTile, StarlightPort.Host, IStarlightTransmission, ILinkableTile {
    static final TransmissionClassRegistry.TransmissionProvider RECEIVER_PROVIDER = new TransmissionClassRegistry.TransmissionProvider() {
        @Override
        public ITransmissionReceiver provideEmptyNode() {
            return new Receiver(BlockPos.ORIGIN);
        }

        @Override
        public String getIdentifier() {
            return Tags.MOD_ID + ":starlight_hatch_receiver";
        }
    };
    static final SourceClassRegistry.SourceProvider SOURCE_PROVIDER = new SourceClassRegistry.SourceProvider() {
        @Override
        public IIndependentStarlightSource provideEmptySource() {
            return new Source(null);
        }

        @Override
        public String getIdentifier() {
            return Tags.MOD_ID + ":starlight_hatch_source";
        }
    };
    final StarlightPort port;
    private boolean networkAttached;
    private int ticks;

    private StarlightHatchTile(boolean output) {
        port = new StarlightPort(this, output);
    }

    @Override
    public final StarlightPort starlightPort() {
        return port;
    }

    @Override
    public final boolean canBeRotated() {
        return false;
    }

    @Override
    public final @NotNull World getTrWorld() {
        return world;
    }

    @Override
    public final @NotNull BlockPos getTrPos() {
        return pos;
    }

    @Override
    public final World getLinkWorld() {
        return world;
    }

    @Override
    public final BlockPos getLinkPos() {
        return pos;
    }

    @Override
    public void onLoad() {
        super.onLoad();
        port.load();
        ticks = 0;
        networkAttached = false;
    }

    @Override
    protected final void onChunkUnloaded() {
        port.unload();
    }

    @Override
    protected final void setRemoved() {
        port.unload();
        networkAttached = false;
    }

    @Override
    protected final void clearRemoved() {
        port.load();
    }

    @Override
    public void saveAdditional(@NotNull NBTTagCompound tag) {
        super.saveAdditional(tag);
        port.write(tag);
    }

    @Override
    public void loadTag(@NotNull NBTTagCompound tag) {
        super.loadTag(tag);
        port.read(tag);
    }

    @Override
    public final void serverTick() {
        if (!networkAttached) attachToNetwork();
        tickStarlight(++ticks);
        port.flushChanges();
    }

    private void attachToNetwork() {
        var network = WorldNetworkHandler.getNetworkHandler(world);
        if (network.getTransmissionNode(pos) == null) {
            addEndpoint(network);
            var node = network.getTransmissionNode(pos);
            if (node == null) {
                PrototypeEngineering.LOGGER.error("Astral Sorcery did not create a starlight node in dimension {} at {}", world.provider.getDimension(), pos);
            } else if (node.needsUpdate()) {
                StarlightUpdateHandler.getInstance().addNode(world, node);
            }
        }
        networkAttached = true;
    }

    final void removeFromNetwork() {
        var network = WorldNetworkHandler.getNetworkHandler(world);
        var node = network.getTransmissionNode(pos);
        if (node != null) {
            StarlightUpdateHandler.getInstance().removeNode(world, node);
            removeEndpoint(network);
        }
        networkAttached = false;
    }

    abstract void addEndpoint(WorldNetworkHandler network);

    abstract void removeEndpoint(WorldNetworkHandler network);

    abstract void tickStarlight(int tick);

    public static final class Input extends StarlightHatchTile implements IStarlightReceiver {
        private double skyDensity = -1;
        private double skyStrength;
        private double receivedRemainder;

        public Input() {
            super(false);
        }

        @Override
        public String getUnLocalizedDisplayName() {
            return "tile.prototype_eng.starlight_input_hatch.name";
        }

        @Override
        public @NotNull ITransmissionReceiver provideEndpoint(BlockPos pos) {
            return new Receiver(pos);
        }

        @Override
        public void onLinkCreate(EntityPlayer player, BlockPos other) {
        }

        @Override
        public boolean tryLink(EntityPlayer player, BlockPos other) {
            return false;
        }

        @Override
        public boolean tryUnlink(EntityPlayer player, BlockPos other) {
            return false;
        }

        @Override
        public List<BlockPos> getLinkedPositions() {
            return List.of();
        }

        @Override
        public void onLoad() {
            super.onLoad();
            skyDensity = -1;
            skyStrength = 0;
        }

        @Override
        void addEndpoint(WorldNetworkHandler network) {
            network.addTransmissionTile(this);
        }

        @Override
        void removeEndpoint(WorldNetworkHandler network) {
            network.removeTransmission(this);
        }

        @Override
        void tickStarlight(int tick) {
            var sky = ConstellationSkyHandler.getInstance();
            if (tick == 1 || (tick & 15) == 0) {
                skyStrength = 0;
                if (pos.getY() > 40 && sky.getWorldHandler(world) != null
                    && MiscUtils.canSeeSky(world, pos.up(), false, false)) {
                    if (skyDensity < 0) {
                        double altitude = Math.min(1.5, (pos.getY() - 20) / 100.0);
                        skyDensity = altitude * (0.5 + 0.5 * SkyCollectionHelper.getSkyNoiseDistribution(world, pos));
                    }
                    skyStrength = skyDensity;
                }
            }
            if (skyStrength > 0 && !port.transferBlocked())
                port.transfer(Math.round(32 * skyStrength * (0.15 + 0.85 * sky.getCurrentDaytimeDistribution(world))), true);
        }

        private void receive(@Nullable IWeakConstellation type, double power) {
            if (!(power > 0) || !Double.isFinite(power)) return;
            double points = receivedRemainder + Math.min(port.capacity(), power * StarlightPort.POINTS_PER_BEAM_UNIT);
            long whole = (long) points;
            receivedRemainder = points - whole;
            port.transfer(whole, true);
            if (type != null) port.observeBeam(type.getUnlocalizedName());
        }
    }

    public static final class Output extends StarlightHatchTile implements IStarlightSource {
        private static final int MAX_EMISSION = 2_000;
        private final ObjectArrayList<BlockPos> links = new ObjectArrayList<>();
        private final List<BlockPos> linkView = Collections.unmodifiableList(links);
        private boolean linkedBefore;
        private boolean seesSky;
        private boolean sourceChanged;

        public Output() {
            super(true);
        }

        @Override
        public String getUnLocalizedDisplayName() {
            return "tile.prototype_eng.starlight_output_hatch.name";
        }

        @Override
        public @NotNull IIndependentStarlightSource provideNewSourceNode() {
            return new Source(Constellations.aevitas);
        }

        @Override
        public @NotNull ITransmissionSource provideSourceNode(BlockPos pos) {
            return new SimpleTransmissionSourceNode(pos);
        }

        @Override
        public boolean doesAcceptLinks() {
            return false;
        }

        @Override
        public List<BlockPos> getLinkedPositions() {
            return linkView;
        }

        @Override
        public boolean needToUpdateStarlightSource() {
            return sourceChanged;
        }

        @Override
        public void markUpdated() {
            sourceChanged = false;
        }

        @Override
        void addEndpoint(WorldNetworkHandler network) {
            network.addNewSourceTile(this);
            for (int i = 0; i < links.size(); i++) TransmissionNetworkHelper.createTransmissionLink(this, links.get(i));
        }

        @Override
        void removeEndpoint(WorldNetworkHandler network) {
            network.removeSource(this);
        }

        @Override
        void tickStarlight(int tick) {
            if ((tick & 15) == 0) {
                boolean visible = MiscUtils.canSeeSky(world, pos, true, seesSky);
                if (visible != seesSky) {
                    seesSky = visible;
                    sourceChanged = true;
                }
            }
            if (port.constellation().isEmpty() && Constellations.aevitas != null)
                port.recordConstellation(Constellations.aevitas.getUnlocalizedName());
        }

        @Override
        public boolean tryLink(EntityPlayer player, BlockPos other) {
            return !pos.equals(other) && TransmissionNetworkHelper.canCreateTransmissionLink(this, other);
        }

        @Override
        public void onLinkCreate(EntityPlayer player, BlockPos other) {
            if (pos.equals(other) || !TransmissionNetworkHelper.createTransmissionLink(this, other)) return;
            if (!links.contains(other)) {
                links.add(other.toImmutable());
                markDirty();
                markForUpdate();
            }
            if (!linkedBefore) {
                linkedBefore = true;
                sourceChanged = true;
            }
        }

        @Override
        public boolean tryUnlink(EntityPlayer player, BlockPos other) {
            if (pos.equals(other) || !TransmissionNetworkHelper.hasTransmissionLink(this, other)) return false;
            TransmissionNetworkHelper.removeTransmissionLink(this, other);
            links.remove(other);
            markDirty();
            markForUpdate();
            return true;
        }

        @Override
        protected void writeToStream(ByteBuf buffer) {
            super.writeToStream(buffer);
            buffer.writeInt(links.size());
            for (int i = 0; i < links.size(); i++) buffer.writeLong(links.get(i).toLong());
        }

        @Override
        protected boolean readFromStream(ByteBuf buffer) {
            boolean redraw = super.readFromStream(buffer);
            int count = buffer.readInt();
            if (count < 0 || count > buffer.readableBytes() / Long.BYTES)
                throw new IllegalArgumentException("Invalid starlight link count: " + count);
            links.clear();
            for (int i = 0; i < count; i++) links.add(BlockPos.fromLong(buffer.readLong()));
            return redraw;
        }

        @Override
        public void saveAdditional(@NotNull NBTTagCompound tag) {
            super.saveAdditional(tag);
            var positions = new NBTTagList();
            for (int i = 0; i < links.size(); i++) {
                var position = new NBTTagCompound();
                NBTHelper.writeBlockPosToNBT(links.get(i), position);
                positions.appendTag(position);
            }
            tag.setTag("linked", positions);
            tag.setBoolean("wasLinkedBefore", linkedBefore);
            tag.setBoolean("doesSeeSky", seesSky);
        }

        @Override
        public void loadTag(@NotNull NBTTagCompound tag) {
            super.loadTag(tag);
            var positions = tag.getTagList("linked", 10);
            links.clear();
            for (int i = 0; i < positions.tagCount(); i++)
                links.add(NBTHelper.readBlockPosFromNBT(positions.getCompoundTagAt(i)));
            linkedBefore = tag.getBoolean("wasLinkedBefore");
            seesSky = tag.getBoolean("doesSeeSky");
            sourceChanged = false;
        }
    }

    private static final class Receiver extends SimpleTransmissionReceiver {
        private Receiver(BlockPos pos) {
            super(pos);
        }

        @Override
        public void onStarlightReceive(World world, boolean loaded, @Nullable IWeakConstellation type, double power) {
            if (loaded && world.getTileEntity(getLocationPos()) instanceof Input input && !input.isInvalid())
                input.receive(type, power);
        }

        @Override
        public TransmissionClassRegistry.TransmissionProvider getProvider() {
            return RECEIVER_PROVIDER;
        }
    }

    private static final class Source extends SimpleIndependentSource {
        private Source(@Nullable IWeakConstellation type) {
            super(type);
        }

        @Override
        public float produceStarlightTick(World world, BlockPos pos) {
            if (getStarlightType() == null || !world.isBlockLoaded(pos) || !(world.getTileEntity(pos) instanceof Output output)
                || output.isInvalid() || output.getLinkedPositions().isEmpty()) return 0;
            return output.port.transfer(Output.MAX_EMISSION, false) / (float) StarlightPort.POINTS_PER_BEAM_UNIT;
        }

        @Override
        public void informTileStateChange(IStarlightSource tile) {
        }

        @Override
        public void threadedUpdateProximity(BlockPos at, Map<BlockPos, IIndependentStarlightSource> sources) {
        }

        @Override
        public SourceClassRegistry.SourceProvider getProvider() {
            return SOURCE_PROVIDER;
        }
    }
}
