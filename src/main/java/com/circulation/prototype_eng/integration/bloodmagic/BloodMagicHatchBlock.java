package com.circulation.prototype_eng.integration.bloodmagic;

import com.circulation.prototype_eng.PrototypeEngineering;
import com.circulation.prototype_eng.Tags;
import com.circulation.prototype_eng.block.HatchBlock;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.ChunkCache;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import org.jetbrains.annotations.NotNull;

public class BloodMagicHatchBlock extends HatchBlock<BloodMagicHatchTile> {
    private final BloodMagicHatchTile.Kind kind;

    public BloodMagicHatchBlock(BloodMagicHatchTile.Kind kind) {
        super(new ResourceLocation(Tags.MOD_ID, switch (kind) {
            case LIFE_ESSENCE -> "life_essence_hatch";
            case WILL_INPUT -> "demon_will_input_hatch";
            case WILL_OUTPUT -> "demon_will_output_hatch";
        }), BloodMagicHatchTile.class, 5);
        this.kind = kind;
    }

    @Override
    protected BloodMagicHatchTile createHatch(World world, IBlockState state) {
        return new BloodMagicHatchTile(kind);
    }

    @Override
    protected NBTTagCompound itemDropData(BloodMagicHatchTile tile) {
        return new NBTTagCompound();
    }

    @Override
    public boolean onBlockActivated(@NotNull World world, @NotNull BlockPos pos, @NotNull IBlockState state, EntityPlayer player,
                                    @NotNull EnumHand hand, @NotNull EnumFacing side, float hitX, float hitY, float hitZ) {
        if (kind != BloodMagicHatchTile.Kind.LIFE_ESSENCE || player.isSneaking() || !world.isBlockModifiable(player, pos))
            return false;
        var tile = getTileEntity(world, pos);
        if (tile == null || tile.isInvalid()) return false;
        if (!world.isRemote)
            player.openGui(PrototypeEngineering.instance, 0, world, pos.getX(), pos.getY(), pos.getZ());
        return true;
    }

    public static final class LifeEssence extends BloodMagicHatchBlock {
        static final PropertyEnum<BloodMagicHatchTile.OrbAppearance> ORB = PropertyEnum.create("orb", BloodMagicHatchTile.OrbAppearance.class);

        public LifeEssence() {
            super(BloodMagicHatchTile.Kind.LIFE_ESSENCE);
            setDefaultState(getDefaultState().withProperty(ORB, BloodMagicHatchTile.OrbAppearance.EMPTY));
            setOpaque();
            setFullSize();
        }

        @Override
        protected @NotNull BlockStateContainer createBlockState() {
            return createBlockState(ORB);
        }

        @Override
        public @NotNull IBlockState getActualState(@NotNull IBlockState state, @NotNull IBlockAccess world, @NotNull BlockPos pos) {
            var tile = world instanceof ChunkCache cache ? cache.getTileEntity(pos, Chunk.EnumCreateEntityType.CHECK) : world.getTileEntity(pos);
            return tile instanceof BloodMagicHatchTile hatch ? state.withProperty(ORB, hatch.orbAppearance()) : state;
        }
    }
}
