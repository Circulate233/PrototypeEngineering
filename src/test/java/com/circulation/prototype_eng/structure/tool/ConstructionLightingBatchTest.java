package com.circulation.prototype_eng.structure.tool;

import com.circulation.prototype_eng.util.BlockPos2ObjectMap;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.profiler.Profiler;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.GameType;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.storage.SaveHandlerMP;
import net.minecraft.world.storage.WorldInfo;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConstructionLightingBatchTest {
    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    private static void write(TestChunk chunk, ConstructionLightingBatch batch, BlockPos pos, IBlockState after) {
        var before = chunk.getBlockState(pos);
        var placement = ConstructionPlacement.route(before, after, ConstructionPlacement.isStatic(after));
        assertTrue(placement.write(chunk.getWorld(), pos, chunk, before, after, batch));
    }

    @Test
    void intermediateWritesAndRollbackUseTheFinalChunkStateAtAFullCoordinate() {
        var world = new TestWorld();
        var chunk = new TestChunk(world);
        var batch = new ConstructionLightingBatch();
        var rolledBack = new BlockPos(-16, 71, 33);
        var committed = rolledBack.up();
        var external = committed.east();
        var air = Blocks.AIR.getDefaultState();
        var stone = Blocks.STONE.getDefaultState();
        var snapshot = ConstructionPlacement.snapshot(world, rolledBack, air);
        write(chunk, batch, rolledBack, stone);
        ConstructionPlacement.restore(world, chunk, snapshot, stone, batch);
        assertEquals(air, chunk.getBlockState(rolledBack));
        assertFalse(world.restoringBlockSnapshots);
        write(chunk, batch, committed, Blocks.STONE.getDefaultState());
        write(chunk, batch, committed, Blocks.GLOWSTONE.getDefaultState());
        write(chunk, batch, external, Blocks.STONE.getDefaultState());
        chunk.setBlockState(external, Blocks.AIR.getDefaultState());

        batch.flushLighting();

        assertEquals(List.of(new LightCheck(EnumSkyBlock.SKY, committed), new LightCheck(EnumSkyBlock.BLOCK, committed)), world.checks);
        assertFalse(batch.hasPending());
    }

    @Test
    void anEmissionChangeAtTheSameOpacityOnlyUpdatesBlockLight() {
        var world = new TestWorld();
        var chunk = new TestChunk(world);
        var batch = new ConstructionLightingBatch();
        var pos = new BlockPos(-12, 71, 35);
        chunk.setBlockState(pos, Blocks.STONE.getDefaultState());
        write(chunk, batch, pos, Blocks.GLOWSTONE.getDefaultState());

        batch.flushLighting();
        assertEquals(List.of(new LightCheck(EnumSkyBlock.BLOCK, pos)), world.checks);
        assertFalse(batch.hasPending());
    }

    @Test
    void alreadySettledOpaqueBlocksSkipLightPropagation() {
        var world = new TestWorld();
        var chunk = new TestChunk(world);
        chunk.skyLight = 0;
        chunk.blockLight = 0;
        var batch = new ConstructionLightingBatch();
        var pos = new BlockPos(-12, 71, 35);
        write(chunk, batch, pos, Blocks.STONE.getDefaultState());
        write(chunk, batch, pos.up(), Blocks.GLOWSTONE.getDefaultState());

        batch.flushLighting();

        assertEquals(List.of(new LightCheck(EnumSkyBlock.BLOCK, pos.up())), world.checks);
        assertFalse(batch.hasPending());
    }

    @Test
    void deferredNativeNotificationsMergeOnlyTheSameSourceAndDoNotBorrowMutablePositions() {
        var world = new TestWorld();
        var chunk = new TestChunk(world);
        var batch = new ConstructionLightingBatch();
        var first = new BlockPos(-10, 65, 34);
        var second = first.east();
        var cursor = new BlockPos.MutableBlockPos(first);
        var air = Blocks.AIR.getDefaultState();
        var stone = Blocks.STONE.getDefaultState();
        var brick = Blocks.BRICK_BLOCK.getDefaultState();
        chunk.setBlockState(first, stone);
        ConstructionPlacement.CHUNK.notify(world, cursor, chunk, air, stone, batch);
        cursor.setPos(second.getX(), second.getY(), second.getZ());
        chunk.setBlockState(second, brick);
        ConstructionPlacement.CHUNK.notify(world, cursor, chunk, air, brick, batch);
        chunk.setBlockState(first, brick);
        ConstructionPlacement.CHUNK.notify(world, first, chunk, stone, brick, batch);
        var unchanged = second.up();
        chunk.setBlockState(unchanged, stone);
        ConstructionPlacement.CHUNK.notify(world, unchanged, chunk, air, stone, batch);
        chunk.setBlockState(unchanged, air);
        ConstructionPlacement.CHUNK.notify(world, unchanged, chunk, stone, air, batch);

        assertTrue(world.notifications.isEmpty());
        assertTrue(batch.hasNotifications());
        batch.flushNotifications();
        assertEquals(List.of(new Change(first, air, brick), new Change(second, air, brick)), world.notifications);
        assertFalse(batch.hasPending());
    }

    @Test
    void repeatedSourceAfterCancellationKeepsItsNewOrderAndFullHeight() {
        var world = new TestWorld();
        var chunk = new TestChunk(world);
        var batch = new ConstructionLightingBatch();
        var low = new BlockPos(-16, 0, 32);
        var high = new BlockPos(-16, 255, 32);
        var air = Blocks.AIR.getDefaultState();
        var stone = Blocks.STONE.getDefaultState();
        var brick = Blocks.BRICK_BLOCK.getDefaultState();
        var placement = ConstructionPlacement.route(air, stone, ConstructionPlacement.isStatic(stone));
        write(chunk, batch, low, stone);
        placement.notify(world, low, chunk, air, stone, batch);
        write(chunk, batch, high, stone);
        placement.notify(world, high, chunk, air, stone, batch);
        write(chunk, batch, low, air);
        placement.notify(world, low, chunk, stone, air, batch);
        write(chunk, batch, low, brick);
        placement.notify(world, low, chunk, air, brick, batch);
        batch.flushLighting();
        batch.flushNotifications();
        assertEquals(List.of(new Change(high, air, stone), new Change(low, air, brick)), world.notifications);
        assertEquals(List.of(new LightCheck(EnumSkyBlock.SKY, low), new LightCheck(EnumSkyBlock.BLOCK, low),
            new LightCheck(EnumSkyBlock.SKY, high), new LightCheck(EnumSkyBlock.BLOCK, high)), world.checks);
    }

    @Test
    void repeatedWritesAcrossHeightBandsKeepDistinctLightsAndRollbackOnlyTheRestoredPosition() {
        var world = new TestWorld() {
            @Override
            public boolean isOutsideBuildHeight(@NotNull BlockPos pos) {
                return pos.getY() < BlockPos2ObjectMap.MIN_Y || pos.getY() > BlockPos2ObjectMap.MAX_Y;
            }
        };
        var chunk = new TestChunk(world);
        var batch = new ConstructionLightingBatch();
        var air = Blocks.AIR.getDefaultState();
        var stone = Blocks.STONE.getDefaultState();
        var expected = new ArrayList<Change>();
        var lights = new ArrayList<LightCheck>();
        var restored = new BlockPos(-10, -1, 37);
        for (int y : new int[]{-64, 192, 319, 63, -1, 255, 0, 256, BlockPos2ObjectMap.MIN_Y, BlockPos2ObjectMap.MAX_Y}) {
            var pos = new BlockPos(-10, y, 37);
            write(chunk, batch, pos, stone);
            batch.notify(chunk, pos, air, stone);
            if (pos.equals(restored)) {
                write(chunk, batch, pos, air);
                batch.notify(chunk, pos, stone, air);
                continue;
            }
            expected.add(new Change(pos, air, stone));
            lights.add(new LightCheck(EnumSkyBlock.SKY, pos));
            lights.add(new LightCheck(EnumSkyBlock.BLOCK, pos));
        }
        batch.flushLighting();
        batch.flushNotifications();
        assertEquals(expected, world.notifications);
        assertEquals(lights, world.checks);

        write(chunk, batch, restored, stone);
        batch.notify(chunk, restored, air, stone);
        write(chunk, batch, restored.up(256), air);
        batch.notify(chunk, restored.up(256), stone, air);
        batch.flushLighting();
        batch.flushNotifications();
        assertEquals(new Change(restored, air, stone), world.notifications.get(expected.size()));
        assertEquals(new Change(restored.up(256), stone, air), world.notifications.getLast());
        assertFalse(batch.hasPending());
    }

    @Test
    void reusedIndicesKeepCrossSectionSourcesSeparateAndPublishOnlyFinalChanges() {
        var world = new TestWorld();
        var chunk = new TestChunk(world);
        var batch = new ConstructionLightingBatch();
        var air = Blocks.AIR.getDefaultState();
        var stone = Blocks.STONE.getDefaultState();
        var brick = Blocks.BRICK_BLOCK.getDefaultState();
        var expected = new ArrayList<Change>();
        for (int y = 0; y < 256; y += 3) {
            for (int x = -16; x < 0; x++) {
                for (int z = 32; z < 48; z += 3) {
                    var pos = new BlockPos(x, y, z);
                    chunk.setBlockState(pos, stone);
                    batch.notify(chunk, pos, air, stone);
                    expected.add(new Change(pos, air, stone));
                }
            }
        }
        batch.flushNotifications();
        assertEquals(expected, world.notifications);
        world.notifications.clear();
        var reversed = new ArrayList<Change>();
        for (var entry : expected.reversed()) {
            var pos = entry.pos();
            chunk.setBlockState(pos, brick);
            batch.notify(chunk, pos, stone, air);
            batch.notify(chunk, pos, air, brick);
            reversed.add(new Change(pos, stone, brick));
        }
        batch.flushNotifications();
        assertEquals(reversed, world.notifications);
    }

    @Test
    void aNativeReplacementInvalidatesOnlyTheSupersededSourceNotice() {
        var world = new TestWorld();
        var chunk = new TestChunk(world);
        var batch = new ConstructionLightingBatch();
        var first = new BlockPos(-10, 65, 34);
        var second = first.east();
        var air = Blocks.AIR.getDefaultState();
        var stone = Blocks.STONE.getDefaultState();
        chunk.setBlockState(first, stone);
        ConstructionPlacement.CHUNK.notify(world, first, chunk, air, stone, batch);
        chunk.setBlockState(second, stone);
        ConstructionPlacement.CHUNK.notify(world, second, chunk, air, stone, batch);
        chunk.setBlockState(first, Blocks.DIRT.getDefaultState());

        batch.flushNotifications();

        assertEquals(List.of(new Change(second, air, stone)), world.notifications);
        assertFalse(batch.hasPending());
    }

    @Test
    void settlingAnotherTickDoesNotReplayEarlierLightingOrNotifications() {
        var world = new TestWorld();
        var chunk = new TestChunk(world);
        var batch = new ConstructionLightingBatch();
        var first = new BlockPos(-12, 71, 35);
        var second = first.up();
        var air = Blocks.AIR.getDefaultState();
        var stone = Blocks.STONE.getDefaultState();
        write(chunk, batch, first, stone);
        ConstructionPlacement.CHUNK.notify(world, first, chunk, air, stone, batch);
        batch.flushLighting();
        batch.flushNotifications();
        write(chunk, batch, second, stone);
        ConstructionPlacement.CHUNK.notify(world, second, chunk, air, stone, batch);
        batch.flushLighting();
        batch.flushNotifications();

        assertEquals(List.of(new LightCheck(EnumSkyBlock.SKY, first), new LightCheck(EnumSkyBlock.BLOCK, first),
            new LightCheck(EnumSkyBlock.SKY, second), new LightCheck(EnumSkyBlock.BLOCK, second)), world.checks);
        assertEquals(List.of(new Change(first, air, stone), new Change(second, air, stone)), world.notifications);
        assertFalse(batch.hasPending());
    }

    @Test
    void unloadingOneWorldDiscardsOnlyItsPendingLightingAndNotifications() {
        var overworld = new TestWorld();
        var other = new TestWorld();
        var overworldChunk = new TestChunk(overworld);
        var otherChunk = new TestChunk(other);
        var batch = new ConstructionLightingBatch();
        var pos = new BlockPos(-12, 71, 35);
        var air = Blocks.AIR.getDefaultState();
        var stone = Blocks.STONE.getDefaultState();
        write(overworldChunk, batch, pos, stone);
        write(otherChunk, batch, pos, stone);
        ConstructionPlacement.CHUNK.notify(overworld, pos, overworldChunk, air, stone, batch);
        ConstructionPlacement.CHUNK.notify(other, pos, otherChunk, air, stone, batch);

        batch.clear(other);
        batch.flushLighting();
        batch.flushNotifications();

        assertEquals(List.of(new LightCheck(EnumSkyBlock.SKY, pos), new LightCheck(EnumSkyBlock.BLOCK, pos)), overworld.checks);
        assertEquals(List.of(new Change(pos, air, stone)), overworld.notifications);
        assertTrue(other.checks.isEmpty());
        assertTrue(other.notifications.isEmpty());
        assertFalse(batch.hasPending());
    }

    @Test
    void nativeCallbacksCanScheduleMoreWorkInTheChunkBeingFlushed() {
        var batch = new ConstructionLightingBatch();
        var first = new BlockPos(-12, 73, 35);
        var second = first.up();
        var air = Blocks.AIR.getDefaultState();
        var stone = Blocks.STONE.getDefaultState();
        var world = new TestWorld() {
            @Override
            public boolean checkLightFor(@NotNull EnumSkyBlock type, @NotNull BlockPos pos) {
                if (type == EnumSkyBlock.SKY && pos.equals(first))
                    write((TestChunk) getChunk(pos), batch, second, stone);
                return super.checkLightFor(type, pos);
            }

            @Override
            public void markAndNotifyBlock(@NotNull BlockPos pos, @Nullable Chunk chunk, @NotNull IBlockState before,
                                           @NotNull IBlockState after, int flags) {
                super.markAndNotifyBlock(pos, chunk, before, after, flags);
                if (pos.equals(first)) batch.notify(getChunk(pos), second, air, stone);
            }
        };
        var chunk = new TestChunk(world);
        write(chunk, batch, first, stone);
        batch.notify(chunk, first, air, stone);
        batch.flushLighting();
        batch.flushNotifications();

        assertEquals(List.of(new LightCheck(EnumSkyBlock.SKY, first), new LightCheck(EnumSkyBlock.BLOCK, first),
            new LightCheck(EnumSkyBlock.SKY, second), new LightCheck(EnumSkyBlock.BLOCK, second)), world.checks);
        assertEquals(List.of(new Change(first, air, stone), new Change(second, air, stone)), world.notifications);
        assertFalse(batch.hasPending());
    }

    @Test
    void interiorObserversStillReceiveEachDistinctSourceInNativeOrder() {
        var sources = new ArrayList<BlockPos>();
        var world = new TestWorld() {
            @Override
            public void neighborChanged(@NotNull BlockPos pos, @NotNull Block source, @NotNull BlockPos from) {
                sources.add(from);
            }

            @Override
            public void observedNeighborChanged(@NotNull BlockPos pos, @NotNull Block source, @NotNull BlockPos from) {
                if (getBlockState(pos).getBlock() == Blocks.OBSERVER) sources.add(from);
            }
        };
        var chunk = new TestChunk(world);
        var first = new BlockPos(-10, 64, 37);
        var second = first.up(2);
        ConstructionLightingBatch.notifyInterior(world, chunk, first, Blocks.STONE);
        assertTrue(sources.isEmpty());
        chunk.setBlockState(first.up(), Blocks.OBSERVER.getDefaultState());
        ConstructionLightingBatch.notifyInterior(world, chunk, first, Blocks.STONE);
        ConstructionLightingBatch.notifyInterior(world, chunk, second, Blocks.STONE);
        assertEquals(14, sources.size());
        assertEquals(first, sources.get(6));
        assertEquals(second, sources.getLast());
    }

    private record LightCheck(EnumSkyBlock type, BlockPos pos) {
    }

    private record Change(BlockPos pos, IBlockState before, IBlockState after) {
    }

    private static class TestWorld extends World {
        final List<LightCheck> checks = new ArrayList<>();
        final List<Change> notifications = new ArrayList<>();
        private final TestChunks chunks = new TestChunks();

        TestWorld() {
            super(new SaveHandlerMP(), new WorldInfo(new WorldSettings(0, GameType.CREATIVE, false, false, WorldType.DEFAULT), "construction"),
                new WorldProviderSurface() {
                    @Override
                    public boolean hasSkyLight() {
                        return true;
                    }
                }, new Profiler(), false);
            chunkProvider = createChunkProvider();
        }

        @Override
        protected @NotNull IChunkProvider createChunkProvider() {
            return chunks;
        }

        @Override
        protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) {
            return chunkProvider.getLoadedChunk(x, z) != null;
        }

        @Override
        public boolean checkLightFor(@NotNull EnumSkyBlock type, @NotNull BlockPos pos) {
            checks.add(new LightCheck(type, pos));
            return true;
        }

        @Override
        public void markAndNotifyBlock(@NotNull BlockPos pos, @Nullable Chunk chunk, @NotNull IBlockState before, @NotNull IBlockState after, int flags) {
            notifications.add(new Change(pos, before, after));
        }

        private static final class TestChunks implements IChunkProvider {
            private @Nullable TestChunk loaded;

            @Override
            public @Nullable Chunk getLoadedChunk(int x, int z) {
                var chunk = loaded;
                return chunk != null && x == chunk.x && z == chunk.z ? chunk : null;
            }

            @Override
            public @NotNull Chunk provideChunk(int x, int z) {
                var chunk = getLoadedChunk(x, z);
                if (chunk == null) throw new IllegalArgumentException("Unexpected chunk coordinates: " + x + ", " + z);
                return chunk;
            }

            @Override
            public boolean tick() {
                return false;
            }

            @Override
            public @NotNull String makeString() {
                return "Construction test chunk";
            }

            @Override
            public boolean isChunkGeneratedAt(int x, int z) {
                return getLoadedChunk(x, z) != null;
            }
        }
    }

    private static final class TestChunk extends Chunk {
        private final HashMap<BlockPos, IBlockState> states = new HashMap<>();
        int skyLight = 15;
        int blockLight = 1;

        TestChunk(TestWorld world) {
            super(world, -1, 2);
            world.chunks.loaded = this;
        }

        @Override
        public boolean canSeeSky(@NotNull BlockPos pos) {
            return false;
        }

        @Override
        public int getLightFor(@NotNull EnumSkyBlock type, @NotNull BlockPos pos) {
            return type == EnumSkyBlock.SKY ? skyLight : blockLight;
        }

        @Override
        public boolean isLoaded() {
            return true;
        }

        @Override
        public @Nullable IBlockState setBlockState(@NotNull BlockPos pos, @NotNull IBlockState state) {
            var old = getBlockState(pos);
            if (old == state) return null;
            states.put(pos.toImmutable(), state);
            return old;
        }

        @Override
        public @NotNull IBlockState getBlockState(int x, int y, int z) {
            return getBlockState(new BlockPos(x, y, z));
        }

        @Override
        public @NotNull IBlockState getBlockState(@NotNull BlockPos pos) {
            return states.getOrDefault(pos, Blocks.AIR.getDefaultState());
        }
    }
}
