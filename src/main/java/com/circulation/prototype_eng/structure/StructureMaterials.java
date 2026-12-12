package com.circulation.prototype_eng.structure;

import ae2.api.stacks.AEFluidKey;
import ae2.api.stacks.AEItemKey;
import ae2.api.stacks.GenericStack;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.IFluidBlock;
import org.jetbrains.annotations.Nullable;

import java.util.function.Supplier;

public final class StructureMaterials {
    private StructureMaterials() {
    }

    public static boolean matchesItem(AEItemKey key, ItemStack stack) {
        var expected = key.getReadOnlyStack();
        if (!ItemStack.areItemsEqual(expected, stack) || expected.getItemDamage() != stack.getItemDamage()) return false;
        // AE normalizes the count and removes empty tags before comparing item capabilities.
        var tag = stack.getTagCompound();
        if (tag == null && !expected.hasTagCompound() && expected.areCapsCompatible(stack)) return true;
        if (stack.getCount() == 1 && tag != null && !tag.isEmpty()) return ItemStack.areItemStacksEqual(expected, stack);
        return key.matches(stack);
    }

    public static @Nullable Fluid fluid(IBlockState state) {
        if (state.getBlock() instanceof IFluidBlock block) return block.getFluid();
        var fluid = FluidRegistry.lookupFluidForBlock(state.getBlock());
        if (fluid == null && state.getMaterial() == Material.WATER) fluid = FluidRegistry.WATER;
        if (fluid == null && state.getMaterial() == Material.LAVA) fluid = FluidRegistry.LAVA;
        return fluid;
    }

    public static @Nullable GenericStack resource(World world, BlockPos position, IBlockState state,
                                                  EntityPlayer player, @Nullable String tileNbt) {
        return resolve(state, () -> {
            try (var picks = new StructurePickWorld(world, pos -> world.isBlockLoaded(pos, false)
                ? world.getBlockState(pos) : Blocks.AIR.getDefaultState())) {
                return picks.pickMaterial(state, position, player, tileNbt);
            }
        });
    }

    public static @Nullable GenericStack resource(StructurePickWorld picks, IBlockState state, BlockPos position,
                                                  EntityPlayer player, @Nullable String tileNbt) {
        return resolve(state, () -> picks.pickMaterial(state, position, player, tileNbt));
    }

    @SuppressWarnings("DataFlowIssue")
    private static @Nullable GenericStack resolve(IBlockState state, Supplier<@Nullable GenericStack> pick) {
        var fluid = fluid(state);
        if (fluid != null) return new GenericStack(AEFluidKey.of(fluid), Fluid.BUCKET_VOLUME);
        if (state.getMaterial().isLiquid() || state.getMaterial() == Material.AIR) return null;
        return pick.get();
    }
}
