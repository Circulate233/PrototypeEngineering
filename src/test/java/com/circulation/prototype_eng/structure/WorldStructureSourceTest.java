package com.circulation.prototype_eng.structure;

import com.circulation.prototype_eng.api.machine.lifecycle.MachineIdentity;
import com.circulation.prototype_eng.api.machine.lifecycle.MachineLifecycleHost;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeWorkBudget;
import com.circulation.prototype_eng.api.structure.StructureBounds;
import com.circulation.prototype_eng.api.structure.StructureQueries;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.profiler.Profiler;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.GameType;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.gen.ChunkProviderServer;
import net.minecraft.world.storage.SaveHandlerMP;
import net.minecraft.world.storage.WorldInfo;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorldStructureSourceTest {
    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void loadedPointsAndJoinedReadsRespectTheWorldPredicateWithoutAHeightGetter() {
        var world = new TestWorld();
        var source = world.source();
        world.load(0);
        for (int y : new int[]{-65, -64, -1, 0, 255, 256, 319, 320}) {
            var pos = new BlockPos(1, y, 1);
            var bounds = StructureBounds.at(pos);
            boolean valid = !world.isOutsideBuildHeight(pos);
            assertEquals(valid, source.isAreaLoaded(bounds));
            var read = source.beginNativeAreaRead(bounds);
            assertFalse(read.advance(new RecipeWorkBudget(0)));
            assertTrue(read.advance(new RecipeWorkBudget(1)));
            assertEquals(valid, read.result());
            try (var window = source.beginNativeWorkerRead(StructureQueries.BLOCK_STATE, pos)) {
                if (valid) {
                    assertNotNull(window);
                    assertSame(world.getBlockState(pos), CompletableFuture.supplyAsync(window::read).join());
                } else assertNull(window);
            }
        }
        assertNull(source.beginNativeWorkerRead(StructureQueries.BLOCK_STATE, new BlockPos(16, -32, 0)));
    }

    @Test
    void areasIntersectingTheWorldVisitOnlyLoadedColumnsWithinBudget() {
        var world = new TestWorld();
        var source = world.source();
        world.load(0);
        var bounds = new StructureBounds(new BlockPos(0, -80, 0), new BlockPos(16, 330, 0));
        assertFalse(source.isAreaLoaded(bounds));
        var missing = source.beginNativeAreaRead(bounds);
        assertFalse(missing.advance(new RecipeWorkBudget(1)));
        assertTrue(missing.advance(new RecipeWorkBudget(1)));
        assertFalse(missing.result());
        world.load(1);
        for (var area : new StructureBounds[]{bounds,
            new StructureBounds(new BlockPos(0, -70, 0), new BlockPos(16, -64, 0)),
            new StructureBounds(new BlockPos(0, 319, 0), new BlockPos(16, 330, 0))}) {
            assertTrue(source.isAreaLoaded(area));
            var cursor = source.beginNativeAreaRead(area);
            assertFalse(cursor.advance(new RecipeWorkBudget(1)));
            assertTrue(cursor.advance(new RecipeWorkBudget(1)));
            assertTrue(cursor.result());
        }
        assertFalse(source.isAreaLoaded(new StructureBounds(new BlockPos(0, -70, 0), new BlockPos(16, -65, 0))));
        assertFalse(source.isAreaLoaded(new StructureBounds(new BlockPos(0, 320, 0), new BlockPos(16, 330, 0))));
    }

    private record Host(TestWorld world, MachineIdentity identity) implements MachineLifecycleHost {
        @Override
        public void requireServerThread() {
            assertSame(world.owner, Thread.currentThread());
        }
    }

    private static final class TestWorld extends World {
        private final Thread owner = Thread.currentThread();

        TestWorld() {
            super(new SaveHandlerMP(), new WorldInfo(new WorldSettings(0, GameType.CREATIVE, false, false, WorldType.DEFAULT), "height"),
                new WorldProviderSurface(), new Profiler(), false);
            chunkProvider = createChunkProvider();
        }

        WorldStructureSource source() {
            var identity = new MachineIdentity(new ResourceLocation("test", "height"), 0, new BlockPos(0, -20, 0));
            return new WorldStructureSource(new Host(this, identity));
        }

        @Override
        @SuppressWarnings("DataFlowIssue") // Only the loaded chunk map is used. Any attempt to load a missing chunk must fail.
        protected @NotNull ChunkProviderServer createChunkProvider() {
            return new ChunkProviderServer(null, null, null);
        }

        void load(int x) {
            ((ChunkProviderServer) chunkProvider).loadedChunks.put(ChunkPos.asLong(x, 0), new Chunk(this, x, 0) {
                @Override
                public boolean isLoaded() {
                    return true;
                }

                @Override
                public @NotNull IBlockState getBlockState(@NotNull BlockPos pos) {
                    return pos.getY() < 0 ? Blocks.STONE.getDefaultState() : Blocks.GLASS.getDefaultState();
                }
            });
        }

        @Override
        public boolean isOutsideBuildHeight(@NotNull BlockPos pos) {
            assertSame(owner, Thread.currentThread());
            return pos.getY() < -64 || pos.getY() > 319;
        }

        @Override
        protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) {
            assertFalse(allowEmpty);
            return ((ChunkProviderServer) chunkProvider).chunkExists(x, z);
        }
    }
}
