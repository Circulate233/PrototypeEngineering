package com.circulation.prototype_eng.integration.bloodmagic;

import com.circulation.prototype_eng.Tags;
import com.circulation.prototype_eng.PrototypeEngineering;
import com.circulation.prototype_eng.block.HatchBlock;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.jetbrains.annotations.NotNull;

public final class BloodMagicHatchBlock extends HatchBlock<BloodMagicHatchTile> {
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
    protected NBTTagCompound itemDropData(BloodMagicHatchTile tile) { return new NBTTagCompound(); }

    @Override
    public boolean onBlockActivated(@NotNull World world, @NotNull BlockPos pos, @NotNull IBlockState state, EntityPlayer player,
                                    @NotNull EnumHand hand, @NotNull EnumFacing side, float hitX, float hitY, float hitZ) {
        if (kind != BloodMagicHatchTile.Kind.LIFE_ESSENCE || player.isSneaking() || !world.isBlockModifiable(player, pos)) return false;
        var tile = getTileEntity(world, pos);
        if (tile == null || tile.isInvalid()) return false;
        if (!world.isRemote) player.openGui(PrototypeEngineering.instance, 0, world, pos.getX(), pos.getY(), pos.getZ());
        return true;
    }
}
