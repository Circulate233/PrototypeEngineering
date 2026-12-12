package com.circulation.prototype_eng.structure.tool;

import ae2.api.stacks.AEItemKey;
import com.circulation.prototype_eng.structure.StructureMaterials;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.NonNullList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.function.Consumer;

final class ConstructionDrops {
    private final NonNullList<ItemStack> drops = NonNullList.create();
    private final Consumer<ItemStack> deliver;
    private @Nullable AEItemKey pending;
    private int count;

    ConstructionDrops(Consumer<ItemStack> deliver) {
        this.deliver = deliver;
    }

    void harvest(World world, BlockPos pos, IBlockState state, @Nullable TileEntity tile, EntityPlayer player, ItemStack tool) {
        var block = state.getBlock();
        if (Block.captureDrops.get()) {
            block.harvestBlock(world, player, pos, state, tile, tool);
            return;
        }
        // Keep Forge's own harvest, silk touch, fortune, drop chance and gamerule checks.
        var previous = Block.capturedDrops.get();
        Block.capturedDrops.set(drops);
        Block.captureDrops.set(true);
        try {
            block.harvestBlock(world, player, pos, state, tile, tool);
        } finally {
            Block.captureDrops.set(false);
            Block.capturedDrops.set(previous);
            try {
                for (int i = 0; i < drops.size(); i++) collect(drops.get(i));
            } finally {
                drops.clear();
            }
        }
    }

    void collect(ItemStack stack) {
        if (stack.isEmpty()) return;
        if (pending != null && (!StructureMaterials.matchesItem(pending, stack)
            || stack.getCount() > pending.getMaxStackSize() - count)) flush();
        if (stack.getCount() >= stack.getMaxStackSize()) {
            deliver.accept(stack);
            return;
        }
        if (pending == null) pending = Objects.requireNonNull(AEItemKey.of(stack));
        count += stack.getCount();
        if (count == pending.getMaxStackSize()) flush();
    }

    void flush() {
        if (pending == null) return;
        var stack = pending.toStack(count);
        pending = null;
        count = 0;
        deliver.accept(stack);
    }
}
