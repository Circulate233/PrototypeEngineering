package com.circulation.prototype_eng.integration.astralsorcery;

import com.circulation.prototype_eng.Tags;
import com.circulation.prototype_eng.block.HatchBlock;
import hellfirepvp.astralsorcery.common.item.tool.ItemLinkingTool;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import org.jetbrains.annotations.NotNull;

import java.util.function.Supplier;

public final class StarlightHatchBlock<T extends StarlightHatchTile> extends HatchBlock<T> {
    private final Supplier<T> factory;

    StarlightHatchBlock(String name, Class<T> tileClass, Supplier<T> factory) {
        super(new ResourceLocation(Tags.MOD_ID, name), tileClass, 5);
        this.factory = factory;
    }

    @Override
    protected T createHatch(World world, IBlockState state) {
        return factory.get();
    }

    @Override
    public void getDrops(@NotNull NonNullList<ItemStack> drops, IBlockAccess world, @NotNull BlockPos pos, @NotNull IBlockState state, int fortune) {
        drops.add(new ItemStack(this));
    }

    @Override
    public boolean onBlockActivated(@NotNull World world, @NotNull BlockPos pos, @NotNull IBlockState state, @NotNull EntityPlayer player,
                                    @NotNull EnumHand hand, @NotNull EnumFacing side, float x, float y, float z) {
        return !(player.getHeldItem(hand).getItem() instanceof ItemLinkingTool) && world.isBlockModifiable(player, pos)
            && super.onBlockActivated(world, pos, state, player, hand, side, x, y, z);
    }

    @Override
    public void breakBlock(@NotNull World world, @NotNull BlockPos pos, @NotNull IBlockState state) {
        if (!world.isRemote) {
            var tile = getTileEntity(world, pos);
            if (tile != null) tile.removeFromNetwork();
        }
        super.breakBlock(world, pos, state);
    }
}
