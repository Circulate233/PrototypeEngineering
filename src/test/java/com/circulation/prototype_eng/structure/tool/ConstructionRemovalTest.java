package com.circulation.prototype_eng.structure.tool;

import ae2.api.config.Actionable;
import ae2.api.stacks.AEItemKey;
import ae2.api.stacks.AEKey;
import ae2.api.stacks.GenericStack;
import com.circulation.prototype_eng.structure.StructureMaterials;
import com.circulation.prototype_eng.structure.StructurePickWorld;
import com.mojang.authlib.GameProfile;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.profiler.Profiler;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityFlowerPot;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.GameType;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.storage.SaveHandlerMP;
import net.minecraft.world.storage.WorldInfo;
import net.minecraftforge.items.ItemStackHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConstructionRemovalTest {
    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void adjacentPicksCanReturnDifferentItemsForTheSameBlockState() {
        var world = new TestWorld();
        var block = new Block(Material.ROCK) {
            @Override
            public @NotNull ItemStack getPickBlock(@NotNull IBlockState state, @NotNull RayTraceResult target,
                                                   @NotNull World world, @NotNull BlockPos pos, @NotNull EntityPlayer player) {
                return new ItemStack(Blocks.STONE, 4).setStackDisplayName("layer" + pos.getY());
            }
        };
        var state = block.getDefaultState();
        try (var picks = new StructurePickWorld(world, world::getBlockState)) {
            var lower = Objects.requireNonNull(StructureMaterials.resource(picks, state, BlockPos.ORIGIN, world.player, null));
            var adjacent = Objects.requireNonNull(StructureMaterials.resource(picks, state, BlockPos.ORIGIN.east(), world.player, null));
            var upper = Objects.requireNonNull(StructureMaterials.resource(picks, state, BlockPos.ORIGIN.up(), world.player, null));
            assertEquals(lower, adjacent);
            assertEquals(AEItemKey.of(new ItemStack(Blocks.STONE).setStackDisplayName("layer0")), lower.what());
            assertEquals(AEItemKey.of(new ItemStack(Blocks.STONE).setStackDisplayName("layer1")), upper.what());
            assertEquals(1, upper.amount());
        }
    }

    @Test
    void networkBatchChargesOnlySuccessfulPlacementsAndReturnsUnusedItemsAtSliceEnd() {
        var player = new TestWorld().player;
        var sources = new ConstructionPayment.Sources(player);
        var cost = new GenericStack(Objects.requireNonNull(AEItemKey.of(new ItemStack(Blocks.STONE))), 1);
        var network = new Stock();
        for (int i = 0; i < 2; i++) {
            var placement = Objects.requireNonNull(sources.prepare(cost, network).payment());
            assertTrue(placement.commit(12));
            placement.finish();
        }
        assertEquals(1, network.simulations);
        assertEquals(1, network.extractions);
        assertEquals(0, network.stock);
        sources.release();
        assertEquals(3, network.stock);
        var blocked = Objects.requireNonNull(sources.prepare(cost, network).payment());
        assertTrue(blocked.commit(4));
        network.connected = false;
        blocked.refund(player);
        sources.release();
        assertEquals(3, player.inventory.getStackInSlot(0).getCount());
        assertSame(Blocks.STONE, Block.getBlockFromItem(player.inventory.getStackInSlot(0).getItem()));
    }

    private static final class Stock implements ConstructionPayment.Network {
        long stock = 5;
        int simulations, extractions;
        boolean connected = true;

        @Override
        public long extract(AEKey key, long amount, Actionable action) {
            long taken = Math.min(stock, amount);
            if (action == Actionable.MODULATE) {
                extractions++;
                stock -= taken;
            } else simulations++;
            return taken;
        }

        @Override
        public long insert(AEKey key, long amount) {
            if (!connected) return 0;
            stock += amount;
            return amount;
        }
    }

    @Test
    void harvestMergesMatchingStacksWithoutMixingMetadataAndRestoresForgeCaptureOnFailure() {
        var received = new ArrayList<ItemStack>();
        var batch = new ConstructionDrops(received::add);
        var world = new TestWorld();
        var block = new HarvestBlock(true, false) {
            @Override
            public void harvestBlock(@NotNull World level, @NotNull EntityPlayer player, @NotNull BlockPos pos,
                                     @NotNull IBlockState state, @Nullable TileEntity tile, @NotNull ItemStack tool) {
                Block.spawnAsEntity(level, pos, new ItemStack(Blocks.STONE, 3));
                Block.spawnAsEntity(level, pos, new ItemStack(Blocks.STONE, 2));
                Block.spawnAsEntity(level, pos, new ItemStack(Blocks.STONE).setStackDisplayName("named"));
                throw new IllegalStateException("harvest interrupted");
            }
        };
        var previous = Block.capturedDrops.get();
        assertThrows(IllegalStateException.class, () -> batch.harvest(world, BlockPos.ORIGIN,
            block.getDefaultState(), null, world.player, ItemStack.EMPTY));
        batch.flush();
        assertFalse(Block.captureDrops.get());
        assertSame(previous, Block.capturedDrops.get());
        assertEquals(2, received.size());
        assertEquals(5, received.getFirst().getCount());
        assertEquals("named", received.getLast().getDisplayName());
    }

    @Test
    void overlappingPaymentsRefundOnlyTheirOwnItemsAfterAnEarlierCommit() {
        var player = new TestWorld().player;
        var sources = new ConstructionPayment.Sources(player);
        var stack = new ItemStack(Blocks.STONE, 5);
        player.inventory.setInventorySlotContents(0, stack);
        var cost = new GenericStack(Objects.requireNonNull(AEItemKey.of(stack)), 1);
        var first = Objects.requireNonNull(sources.prepare(cost, null).payment());
        assertTrue(first.commit());
        first.finish();

        var outer = Objects.requireNonNull(sources.prepare(cost, null).payment());
        assertTrue(outer.commit());
        var inner = Objects.requireNonNull(sources.prepare(cost, null).payment());
        assertTrue(inner.commit());
        inner.finish();
        outer.refund(player);
        assertEquals(3, player.inventory.getStackInSlot(0).getCount());
    }

    @Test
    void refundedPlainBlocksDoNotInheritChangesToTheirFormerStack() {
        var player = new TestWorld().player;
        var sources = new ConstructionPayment.Sources(player);
        var original = new ItemStack(Blocks.STONE, 4);
        var cost = new GenericStack(Objects.requireNonNull(AEItemKey.of(original)), 1);
        player.inventory.setInventorySlotContents(0, original);
        var payment = Objects.requireNonNull(sources.prepare(cost, null).payment());
        assertTrue(payment.commit());
        original.setStackDisplayName("changed");
        payment.refund(player);
        assertEquals(3, original.getCount());
        var returned = player.inventory.getStackInSlot(1);
        assertEquals(1, returned.getCount());
        assertEquals(cost.what(), AEItemKey.of(returned));
    }

    @Test
    void paymentRefundsChangedPlayerSlotAndFindsMovedMaterialsOnRetry() {
        var player = new TestWorld().player;
        var sources = new ConstructionPayment.Sources(player);
        var blocks = new ItemStack(Blocks.STONE, 3);
        player.inventory.setInventorySlotContents(0, blocks);
        var cost = new GenericStack(Objects.requireNonNull(AEItemKey.of(blocks)), 1);
        var first = Objects.requireNonNull(sources.prepare(cost, null).payment());
        assertTrue(first.commit());
        first.finish();
        assertEquals(2, blocks.getCount());
        var stale = Objects.requireNonNull(sources.prepare(cost, null).payment());
        player.inventory.setInventorySlotContents(1, blocks);
        player.inventory.setInventorySlotContents(0, new ItemStack(Items.DIAMOND, 4));
        assertFalse(stale.commit());
        stale.refund(player);
        assertEquals(4, player.inventory.getStackInSlot(0).getCount());
        assertSame(Items.DIAMOND, player.inventory.getStackInSlot(0).getItem());
        var retry = Objects.requireNonNull(sources.prepare(cost, null).payment());
        assertTrue(retry.commit());
        assertEquals(1, blocks.getCount());
        retry.refund(player);
        assertEquals(2, player.inventory.getStackInSlot(1).getCount());
    }

    @Test
    void paymentAcceptsEmptyTagsAndRefundsRenamedSubstitutes() {
        var player = new TestWorld().player;
        var sources = new ConstructionPayment.Sources(player);
        var stack = new ItemStack(Blocks.STONE, 3);
        var cost = new GenericStack(Objects.requireNonNull(AEItemKey.of(stack)), 1);
        stack.setTagCompound(new NBTTagCompound());
        player.inventory.setInventorySlotContents(0, stack);
        var first = Objects.requireNonNull(sources.prepare(cost, null).payment());
        assertTrue(first.commit());
        first.finish();
        assertEquals(2, stack.getCount());

        stack.setStackDisplayName("original");
        var named = new GenericStack(Objects.requireNonNull(AEItemKey.of(stack)), 1);
        var pending = Objects.requireNonNull(sources.prepare(named, null).payment());
        stack.setStackDisplayName("changed");
        assertFalse(pending.commit());
        pending.refund(player);
        var returned = player.inventory.getStackInSlot(0);
        assertEquals("changed", returned.getDisplayName());
        assertEquals(2, returned.getCount());
    }

    @Test
    void preflightRespectsSimulatedExtractionAndKeepsNamedItemsSeparate() {
        var handler = new ItemStackHandler(3) {
            @Override
            public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
                assertTrue(simulate);
                return super.extractItem(slot, Math.min(1, amount), true);
            }
        };
        var stack = new ItemStack(Blocks.STONE, 8).setStackDisplayName("chosen");
        handler.setStackInSlot(0, stack);
        handler.setStackInSlot(1, stack.copy().setStackDisplayName("other"));
        handler.setStackInSlot(2, stack.copy());
        var key = Objects.requireNonNull(AEItemKey.of(stack));
        var stock = new ConstructionPreflight.Stock();
        stock.require(new GenericStack(key, 3));
        for (int slot = 0; slot < handler.getSlots(); slot++) stock.countItems(handler, slot, false);
        assertEquals(1, stock.reserve(stock.requirement(key), stock.localItems(key)));
        assertTrue(stock.admit(new GenericStack(key, 2)));
        assertFalse(stock.admit(new GenericStack(key, 1)));
        assertEquals(8, stack.getCount());
    }

    @Test
    void itemPaymentRechecksTheOffhandAfterTheMainStackRunsOut() {
        var player = new TestWorld().player;
        var blocks = new ItemStack(Blocks.STONE);
        player.inventory.mainInventory.set(0, blocks);
        player.inventory.offHandInventory.set(0, new ItemStack(Blocks.STONE, 2));
        var sources = new ConstructionPayment.Sources(player);
        var cost = new GenericStack(Objects.requireNonNull(AEItemKey.of(blocks)), 1);
        var first = Objects.requireNonNull(sources.prepare(cost, null).payment());
        assertTrue(first.commit());
        first.finish();
        assertTrue(player.inventory.mainInventory.getFirst().isEmpty());
        var second = Objects.requireNonNull(sources.prepare(cost, null).payment());
        assertTrue(second.commit());
        assertEquals(1, player.inventory.offHandInventory.getFirst().getCount());
        second.refund(player);
        assertEquals(2, player.inventory.offHandInventory.getFirst().getCount());
    }

    @Test
    void deferredRemovalCanHarvestWithTheOriginalTileAndTool() {
        var world = new TestWorld();
        var tool = new ItemStack(Items.IRON_PICKAXE);
        var block = new HarvestBlock(true, true) {
            @Override
            public void harvestBlock(@NotNull World world, @NotNull EntityPlayer player, @NotNull BlockPos pos, @NotNull IBlockState state,
                                     @Nullable TileEntity tile, @NotNull ItemStack stack) {
                assertSame(state, world.getBlockState(pos));
                assertSame(world.getTileEntity(pos), tile);
                assertSame(tool, stack);
                super.harvestBlock(world, player, pos, state, tile, stack);
            }
        };

        assertEquals(ConstructionPlacement.Removal.REMOVED, world.remove(block, tool));
        assertSame(Blocks.AIR, world.state.getBlock());
        assertEquals(1, block.harvested);
        assertEquals(1, block.experienceDrops);
    }

    @Test
    void refusedRemovalDoesNotHarvest() {
        var block = new HarvestBlock(false, false);
        assertEquals(ConstructionPlacement.Removal.BLOCKED, new TestWorld().remove(block, ItemStack.EMPTY));
        assertEquals(0, block.harvested);
        assertEquals(0, block.experienceDrops);
    }

    @Test
    void unchangedBlockReportsFailureWithoutAwardingExperience() {
        var world = new TestWorld();
        var block = new HarvestBlock(true, false);
        assertEquals(ConstructionPlacement.Removal.UNCHANGED, world.remove(block, ItemStack.EMPTY));
        assertSame(block, world.state.getBlock());
        assertEquals(1, block.harvested);
        assertEquals(0, block.experienceDrops);
    }

    private static class HarvestBlock extends Block {
        private final boolean accepts;
        private final boolean removeOnHarvest;
        int harvested;
        int experienceDrops;

        HarvestBlock(boolean accepts, boolean removeOnHarvest) {
            super(Material.ROCK);
            this.accepts = accepts;
            this.removeOnHarvest = removeOnHarvest;
        }

        @Override
        public boolean removedByPlayer(@NotNull IBlockState state, @NotNull World world, @NotNull BlockPos pos, @NotNull EntityPlayer player,
                                       boolean willHarvest) {
            assertTrue(willHarvest);
            return accepts;
        }

        @Override
        public void harvestBlock(@NotNull World world, @NotNull EntityPlayer player, @NotNull BlockPos pos, @NotNull IBlockState state,
                                 @Nullable TileEntity tile, @NotNull ItemStack tool) {
            harvested++;
            if (removeOnHarvest) world.setBlockToAir(pos);
        }

        @Override
        public void dropXpOnBlockBreak(@NotNull World world, @NotNull BlockPos pos, int experience) {
            experienceDrops++;
        }
    }

    private static final class TestWorld extends World {
        private final TileEntity tile = new TileEntityFlowerPot();
        private IBlockState state = Blocks.AIR.getDefaultState();

        private final EntityPlayer player = new EntityPlayer(this, new GameProfile(null, "Construction")) {
            @Override
            public boolean isSpectator() {
                return false;
            }

            @Override
            public boolean isCreative() {
                return false;
            }
        };

        TestWorld() {
            super(new SaveHandlerMP(), new WorldInfo(new WorldSettings(0, GameType.SURVIVAL, false, false, WorldType.DEFAULT), "construction"),
                new WorldProviderSurface(), new Profiler(), false);
        }

        ConstructionPlacement.Removal remove(Block block, ItemStack tool) {
            state = block.getDefaultState();
            var chunk = new Chunk(this, 0, 0) {
                @Override
                public @NotNull IBlockState getBlockState(@NotNull BlockPos pos) {
                    return state;
                }
            };
            return ConstructionPlacement.removeWithCallbacks(this, BlockPos.ORIGIN, chunk, state, player, true, tool, 2, false, null);
        }

        @Override
        protected @NotNull IChunkProvider createChunkProvider() {
            throw new UnsupportedOperationException();
        }

        @Override
        protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) {
            return false;
        }

        @Override
        public @NotNull BlockPos getSpawnPoint() {
            return BlockPos.ORIGIN;
        }

        @Override
        public @NotNull IBlockState getBlockState(@NotNull BlockPos pos) {
            return state;
        }

        @Override
        public @NotNull TileEntity getTileEntity(@NotNull BlockPos pos) {
            return tile;
        }

        @Override
        public boolean setBlockToAir(@NotNull BlockPos pos) {
            state = Blocks.AIR.getDefaultState();
            return true;
        }
    }
}
