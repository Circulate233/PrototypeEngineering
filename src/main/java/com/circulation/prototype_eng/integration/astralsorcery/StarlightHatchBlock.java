package com.circulation.prototype_eng.integration.astralsorcery;

import com.circulation.prototype_eng.PrototypeEngineering;
import com.circulation.prototype_eng.Tags;
import com.circulation.prototype_eng.item.PrototypeCreativeTab;
import hellfirepvp.astralsorcery.common.block.network.BlockStarlightNetwork;
import hellfirepvp.astralsorcery.common.constellation.IWeakConstellation;
import hellfirepvp.astralsorcery.common.constellation.distribution.ConstellationSkyHandler;
import hellfirepvp.astralsorcery.common.item.tool.ItemLinkingTool;
import hellfirepvp.astralsorcery.common.lib.Constellations;
import hellfirepvp.astralsorcery.common.starlight.IIndependentStarlightSource;
import hellfirepvp.astralsorcery.common.starlight.IStarlightSource;
import hellfirepvp.astralsorcery.common.starlight.transmission.ITransmissionReceiver;
import hellfirepvp.astralsorcery.common.starlight.transmission.ITransmissionSource;
import hellfirepvp.astralsorcery.common.starlight.transmission.base.SimpleIndependentSource;
import hellfirepvp.astralsorcery.common.starlight.transmission.base.SimpleTransmissionReceiver;
import hellfirepvp.astralsorcery.common.starlight.transmission.base.SimpleTransmissionSourceNode;
import hellfirepvp.astralsorcery.common.starlight.transmission.registry.SourceClassRegistry;
import hellfirepvp.astralsorcery.common.starlight.transmission.registry.TransmissionClassRegistry;
import hellfirepvp.astralsorcery.common.tile.base.TileReceiverBase;
import hellfirepvp.astralsorcery.common.tile.base.TileSourceBase;
import hellfirepvp.astralsorcery.common.util.MiscUtils;
import hellfirepvp.astralsorcery.common.util.SkyCollectionHelper;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

public final class StarlightHatchBlock extends BlockStarlightNetwork {
    private final boolean output;

    StarlightHatchBlock(boolean output) {
        super(Material.IRON);
        this.output = output;
        String name = output ? "starlight_output_hatch" : "starlight_input_hatch";
        setRegistryName(new ResourceLocation(Tags.MOD_ID, name));
        setTranslationKey(Tags.MOD_ID + "." + name);
        setCreativeTab(PrototypeCreativeTab.INSTANCE);
        setHardness(5);
        setResistance(10);
        setSoundType(SoundType.METAL);
        setHarvestLevel("pickaxe", 1);
    }

    @Override public @NotNull EnumBlockRenderType getRenderType(@NotNull IBlockState state) { return EnumBlockRenderType.MODEL; }
    @Override public @NotNull BlockRenderLayer getRenderLayer() { return BlockRenderLayer.CUTOUT; }
    @Override public @NotNull TileEntity createNewTileEntity(@NotNull World world, int meta) { return output ? new Output() : new Input(); }

    @Override
    public boolean onBlockActivated(@NotNull World world, @NotNull BlockPos pos, @NotNull IBlockState state, EntityPlayer player,
                                    @NotNull EnumHand hand, @NotNull EnumFacing side, float x, float y, float z) {
        if (player.isSneaking() || player.getHeldItem(hand).getItem() instanceof ItemLinkingTool
            || !world.isBlockModifiable(player, pos) || !(world.getTileEntity(pos) instanceof StarlightPort.Host)) return false;
        if (!world.isRemote) player.openGui(PrototypeEngineering.instance, 0, world, pos.getX(), pos.getY(), pos.getZ());
        return true;
    }

    public static final class Input extends TileReceiverBase implements StarlightPort.Host {
        private final StarlightPort port = new StarlightPort(this, false);
        private double skyDensity = -1;
        private double skyStrength;
        private double receivedRemainder;

        @Override public StarlightPort starlightPort() { return port; }
        @Override public String getUnLocalizedDisplayName() { return "tile.prototype_eng.starlight_input_hatch.name"; }
        @Override public @NotNull ITransmissionReceiver provideEndpoint(BlockPos pos) { return new Receiver(pos); }
        @Override public void onLoad() {
            super.onLoad();
            skyDensity = -1;
            skyStrength = 0;
            port.load();
        }
        @Override public void onChunkUnload() { port.unload(); super.onChunkUnload(); }
        @Override public void invalidate() { port.unload(); super.invalidate(); }

        @Override
        public void update() {
            super.update();
            if (world.isRemote) return;
            var sky = ConstellationSkyHandler.getInstance();
            if (ticksExisted == 1 || (ticksExisted & 15) == 0) {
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
            if (skyStrength > 0) port.transfer(Math.round(32 * skyStrength * (0.15 + 0.85 * sky.getCurrentDaytimeDistribution(world))), true);
        }

        private void receive(@Nullable IWeakConstellation type, double power) {
            if (!(power > 0) || !Double.isFinite(power)) return;
            double points = receivedRemainder + Math.min(port.capacity(), power * StarlightPort.POINTS_PER_BEAM_UNIT);
            long whole = (long) points;
            receivedRemainder = points - whole;
            port.transfer(whole, true);
            if (type != null) port.observeBeam(type.getUnlocalizedName());
        }

        @Override public void readCustomNBT(NBTTagCompound tag) { super.readCustomNBT(tag); port.read(tag); }
        @Override public void writeCustomNBT(NBTTagCompound tag) { super.writeCustomNBT(tag); port.write(tag); }
    }

    public static final class Output extends TileSourceBase implements StarlightPort.Host {
        private static final int MAX_EMISSION = 2_000;
        private final StarlightPort port = new StarlightPort(this, true);

        @Override public StarlightPort starlightPort() { return port; }
        @Override public String getUnLocalizedDisplayName() { return "tile.prototype_eng.starlight_output_hatch.name"; }
        @Override public @NotNull IIndependentStarlightSource provideNewSourceNode() { return new Source(Constellations.aevitas); }
        @Override public @NotNull ITransmissionSource provideSourceNode(BlockPos pos) { return new SimpleTransmissionSourceNode(pos); }
        @Override protected void updateSkyState(boolean seesSky) {
            if (doesSeeSky() != seesSky) super.updateSkyState(seesSky);
        }
        @Override public void onLoad() { super.onLoad(); port.load(); }
        @Override public void onChunkUnload() { port.unload(); super.onChunkUnload(); }
        @Override public void invalidate() { port.unload(); super.invalidate(); }

        @Override
        public void update() {
            super.update();
            if (!world.isRemote && port.constellation().isEmpty() && Constellations.aevitas != null)
                port.recordConstellation(Constellations.aevitas.getUnlocalizedName());
        }

        @Override public void readCustomNBT(NBTTagCompound tag) { super.readCustomNBT(tag); port.read(tag); }
        @Override public void writeCustomNBT(NBTTagCompound tag) { super.writeCustomNBT(tag); port.write(tag); }
    }

    static final TransmissionClassRegistry.TransmissionProvider RECEIVER_PROVIDER = new TransmissionClassRegistry.TransmissionProvider() {
        @Override public ITransmissionReceiver provideEmptyNode() { return new Receiver(BlockPos.ORIGIN); }
        @Override public String getIdentifier() { return Tags.MOD_ID + ":starlight_hatch_receiver"; }
    };

    static final SourceClassRegistry.SourceProvider SOURCE_PROVIDER = new SourceClassRegistry.SourceProvider() {
        @Override public IIndependentStarlightSource provideEmptySource() { return new Source(null); }
        @Override public String getIdentifier() { return Tags.MOD_ID + ":starlight_hatch_source"; }
    };

    private static final class Receiver extends SimpleTransmissionReceiver {
        private Receiver(BlockPos pos) { super(pos); }

        @Override
        public void onStarlightReceive(World world, boolean loaded, @Nullable IWeakConstellation type, double power) {
            if (loaded && world.getTileEntity(getLocationPos()) instanceof Input input && !input.isInvalid()) input.receive(type, power);
        }

        @Override public TransmissionClassRegistry.TransmissionProvider getProvider() { return RECEIVER_PROVIDER; }
    }

    private static final class Source extends SimpleIndependentSource {
        private Source(@Nullable IWeakConstellation type) { super(type); }

        @Override public float produceStarlightTick(World world, BlockPos pos) {
            if (getStarlightType() == null || !world.isBlockLoaded(pos) || !(world.getTileEntity(pos) instanceof Output output)
                || output.isInvalid() || output.getLinkedPositions().isEmpty()) return 0;
            return output.port.transfer(Output.MAX_EMISSION, false) / (float) StarlightPort.POINTS_PER_BEAM_UNIT;
        }

        @Override public void informTileStateChange(IStarlightSource tile) { }
        @Override public void threadedUpdateProximity(BlockPos at, Map<BlockPos, IIndependentStarlightSource> sources) { }
        @Override public SourceClassRegistry.SourceProvider getProvider() { return SOURCE_PROVIDER; }
    }
}
