package com.circulation.prototype_eng.structure.tool;

import com.circulation.prototype_eng.PrototypeEngineering;
import it.unimi.dsi.fastutil.longs.LongArrays;
import it.unimi.dsi.fastutil.objects.ObjectArrays;
import it.unimi.dsi.fastutil.objects.Reference2ObjectLinkedOpenHashMap;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldServerMulti;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.event.ForgeEventFactory;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.BitSet;
import java.util.EnumSet;

final class ConstructionLightingBatch {
    private final Reference2ObjectLinkedOpenHashMap<Chunk, Lights> lighting = new Reference2ObjectLinkedOpenHashMap<>();
    private final Reference2ObjectLinkedOpenHashMap<Chunk, Notifications> notifications = new Reference2ObjectLinkedOpenHashMap<>();
    private final ArrayDeque<Lights> freeLights = new ArrayDeque<>();
    private final ArrayDeque<Notifications> freeNotifications = new ArrayDeque<>();
    private final ArrayDeque<int[]> freePages = new ArrayDeque<>();
    private final BlockPos.MutableBlockPos neighbor = new BlockPos.MutableBlockPos();

    private @Nullable Lights recentLights;
    private @Nullable Notifications recentUpdates;

    static long lightProperties(IBlockState state, World world, BlockPos pos) {
        return (long) state.getLightOpacity(world, pos) << 32 | Integer.toUnsignedLong(state.getLightValue(world, pos));
    }

    private static int opacity(long properties) {
        return (int) (properties >> 32);
    }

    private static void settleLight(Chunk chunk, BlockPos pos, long before) {
        var world = chunk.getWorld();
        try {
            long after = lightProperties(chunk.getBlockState(pos), world, pos);
            if (before == after) return;
            int opacity = opacity(after);
            // Vanilla only propagates a light change when the source differs from its computed brightness.
            if (opacity(before) != opacity && world.provider.hasSkyLight()) {
                int fixed = chunk.canSeeSky(pos) ? 15 : opacity >= 15 ? 0 : -1;
                if (fixed < 0 || fixed != chunk.getLightFor(EnumSkyBlock.SKY, pos))
                    world.checkLightFor(EnumSkyBlock.SKY, pos);
            }
            if (opacity >= 15 && (int) after == 0 && chunk.getLightFor(EnumSkyBlock.BLOCK, pos) == 0) return;
            world.checkLightFor(EnumSkyBlock.BLOCK, pos);
        } catch (RuntimeException failure) {
            PrototypeEngineering.LOGGER.error("Construction lighting failed at {} in dimension {}", pos, world.provider.getDimension(), failure);
        }
    }

    void light(Chunk chunk, BlockPos pos, long before) {
        var checks = recentLights;
        if (checks == null || checks.chunk != chunk) {
            checks = lighting.get(chunk);
            if (checks == null) {
                checks = freeLights.pollLast();
                if (checks == null) checks = new Lights();
                checks.chunk = chunk;
                lighting.put(chunk, checks);
            }
            recentLights = checks;
        }
        checks.add(pos, before);
    }

    void notify(Chunk chunk, BlockPos pos, IBlockState before, IBlockState after) {
        var updates = recentUpdates;
        if (updates == null || updates.chunk != chunk) {
            updates = notifications.get(chunk);
            if (updates == null) {
                updates = freeNotifications.pollLast();
                if (updates == null) updates = new Notifications();
                updates.chunk = chunk;
                notifications.put(chunk, updates);
            }
            recentUpdates = updates;
        }
        updates.add(pos, before, after);
        if (updates.size == 0) {
            notifications.remove(chunk);
            recentUpdates = null;
            updates.clear();
            freeNotifications.addLast(updates);
        }
    }

    boolean hasPending() {
        return !lighting.isEmpty() || hasNotifications();
    }

    boolean hasNotifications() {
        return !notifications.isEmpty();
    }

    void flushNotifications() {
        while (!notifications.isEmpty()) {
            var chunk = notifications.firstKey();
            var updates = notifications.removeFirst();
            if (updates == recentUpdates) recentUpdates = null;
            if (chunk.isLoaded()) {
                var world = chunk.getWorld();
                for (int i = 0; i < updates.count; i++) {
                    var pos = updates.positions[i];
                    if (pos == null) continue;
                    try {
                        var state = updates.after[i];
                        if (state.equals(chunk.getBlockState(pos)))
                            updates.publish(world, chunk, pos, updates.before[i], state);
                    } catch (RuntimeException failure) {
                        PrototypeEngineering.LOGGER.error("Construction notification failed at {} in dimension {}", pos, world.provider.getDimension(), failure);
                    }
                }
            }
            updates.clear();
            freeNotifications.addLast(updates);
        }
    }

    static void notifyInterior(World world, Chunk chunk, BlockPos pos, Block source) {
        if (ForgeEventFactory.onNeighborNotify(world, pos, world.getBlockState(pos), EnumSet.allOf(EnumFacing.class), true).isCanceled())
            return;
        // A Forge listener can replace any neighbor. Inspect the live chunk only after the event.
        int x = pos.getX();
        int y = pos.getY();
        int z = pos.getZ();
        if (chunk.isLoaded() && world.getChunkProvider().getLoadedChunk(chunk.x, chunk.z) == chunk
            && inert(chunk.getBlockState(x - 1, y, z)) && inert(chunk.getBlockState(x + 1, y, z))
            && inert(chunk.getBlockState(x, y - 1, z)) && inert(chunk.getBlockState(x, y + 1, z))
            && inert(chunk.getBlockState(x, y, z - 1)) && inert(chunk.getBlockState(x, y, z + 1))) return;
        world.neighborChanged(pos.west(), source, pos);
        world.neighborChanged(pos.east(), source, pos);
        world.neighborChanged(pos.down(), source, pos);
        world.neighborChanged(pos.up(), source, pos);
        world.neighborChanged(pos.north(), source, pos);
        world.neighborChanged(pos.south(), source, pos);
        world.updateObservingBlocksAt(pos, source);
    }

    private static boolean inert(IBlockState state) {
        return state.getBlock() == Blocks.AIR || ConstructionPlacement.isStatic(state);
    }

    void flushLighting() {
        while (!lighting.isEmpty()) {
            var chunk = lighting.firstKey();
            var checks = lighting.removeFirst();
            if (checks == recentLights) recentLights = null;
            if (chunk.isLoaded()) {
                for (int i = 0; i < checks.count; i++)
                    settleLight(chunk, checks.positions[i], checks.before[i]);
            }
            checks.clear();
            freeLights.addLast(checks);
        }
    }

    void clear(World world) {
        recentLights = null;
        recentUpdates = null;
        lighting.keySet().removeIf(chunk -> chunk.getWorld() == world);
        notifications.keySet().removeIf(chunk -> chunk.getWorld() == world);
    }

    void clear() {
        recentLights = null;
        recentUpdates = null;
        lighting.clear();
        notifications.clear();
        releaseBuffers();
    }

    void releaseBuffers() {
        freeLights.clear();
        freeNotifications.clear();
        freePages.clear();
    }

    private abstract static class ChunkBatch {
        @Nullable Chunk chunk;
        int count;
        BlockPos[] positions = new BlockPos[16];
        private int[] bands;
        private int lastBand;

        // Keep the first 256 layers directly indexed. Assign storage to other bands only on first use.
        final int localY(int y) {
            return (y & ~255) == 0 ? y : extendedY(y);
        }

        private int extendedY(int y) {
            if (bands == null) bands = new int[16];
            int band = (y >> 8) & 15;
            if (bands[band] == 0) {
                lastBand += 256;
                bands[band] = lastBand;
            }
            return bands[band] | (y & 255);
        }
    }

    private static final class Lights extends ChunkBatch {
        final BitSet seen = new BitSet();
        long[] before = new long[positions.length];

        private int localIndex(BlockPos pos) {
            return (localY(pos.getY()) << 8) | ((pos.getZ() & 15) << 4) | (pos.getX() & 15);
        }

        void add(BlockPos pos, long properties) {
            if (count != 0) {
                if (count == 1) seen.set(localIndex(positions[0]));
                int index = localIndex(pos);
                if (seen.get(index)) return;
                seen.set(index);
            }
            if (count == positions.length) {
                positions = ObjectArrays.grow(positions, count + 1);
                before = LongArrays.grow(before, count + 1);
            }
            positions[count] = pos.toImmutable();
            before[count++] = properties;
        }

        void clear() {
            chunk = null;
            seen.clear();
            Arrays.fill(positions, 0, count, null);
            count = 0;
        }
    }

    private final class Notifications extends ChunkBatch {
        // Each page covers 8 x 4 x 8 cells. Only touched pages need storage.
        int[][] pages;
        int size;
        int firstPage = Integer.MAX_VALUE;
        int lastPage = -1;
        int checkedY = Integer.MIN_VALUE;
        boolean interior;
        IBlockState[] before = new IBlockState[positions.length];
        IBlockState[] after = new IBlockState[positions.length];

        void add(BlockPos pos, IBlockState previous, IBlockState state) {
            if (count == 0) {
                append(pos, previous, state);
                return;
            }
            if (count == 1) {
                if (pages == null) pages = new int[256][];
                page(positions[0])[slot(positions[0])] = 1;
            }
            int[] indices = page(pos);
            int slot = slot(pos);
            int index = indices[slot] - 1;
            if (index < 0) {
                indices[slot] = count + 1;
                append(pos, previous, state);
            } else if (before[index] == state) {
                indices[slot] = 0;
                size--;
                positions[index] = null;
            } else after[index] = state;
        }

        private static int slot(BlockPos pos) {
            return ((pos.getY() & 3) << 6) | ((pos.getZ() & 7) << 3) | (pos.getX() & 7);
        }

        private int[] page(BlockPos pos) {
            int x = pos.getX() & 15;
            int z = pos.getZ() & 15;
            int y = localY(pos.getY());
            int page = (y & ~3) | ((z >> 3) << 1) | (x >> 3);
            if (page >= pages.length) pages = Arrays.copyOf(pages, pages.length << 1);
            int[] indices = pages[page];
            if (indices == null) {
                indices = freePages.pollLast();
                if (indices == null) indices = new int[256];
                pages[page] = indices;
                firstPage = Math.min(firstPage, page);
                lastPage = Math.max(lastPage, page);
            }
            return indices;
        }

        private void append(BlockPos pos, IBlockState previous, IBlockState state) {
            if (count == positions.length) {
                positions = ObjectArrays.grow(positions, count + 1);
                before = ObjectArrays.grow(before, count + 1);
                after = ObjectArrays.grow(after, count + 1);
            }
            size++;
            positions[count] = pos.toImmutable();
            before[count] = previous;
            after[count++] = state;
        }

        private boolean interiorLayer(World world, BlockPos pos) {
            int y = pos.getY();
            if (y != checkedY) {
                interior = !world.isOutsideBuildHeight(neighbor.setPos(pos.getX(), y - 1, pos.getZ()))
                    && !world.isOutsideBuildHeight(neighbor.setPos(pos.getX(), y + 1, pos.getZ()));
                checkedY = y;
            }
            return interior;
        }

        private void publish(World world, Chunk chunk, BlockPos pos, IBlockState previous, IBlockState state) {
            int x = pos.getX() & 15;
            int z = pos.getZ() & 15;
            if ((world.getClass() != WorldServer.class && world.getClass() != WorldServerMulti.class)
                || x == 0 || x == 15 || z == 0 || z == 15 || !interiorLayer(world, pos)
                || state.hasComparatorInputOverride()) {
                world.markAndNotifyBlock(pos, chunk, previous, state, Constants.BlockFlags.DEFAULT);
                return;
            }
            if (chunk.isPopulated()) world.notifyBlockUpdate(pos, previous, state, Constants.BlockFlags.DEFAULT);
            notifyInterior(world, chunk, pos, previous.getBlock());
        }

        void clear() {
            for (int i = firstPage; i <= lastPage; i++) {
                var indices = pages[i];
                if (indices == null) continue;
                Arrays.fill(indices, 0);
                freePages.addLast(indices);
                pages[i] = null;
            }
            firstPage = Integer.MAX_VALUE;
            lastPage = -1;
            checkedY = Integer.MIN_VALUE;
            chunk = null;
            size = 0;
            Arrays.fill(positions, 0, count, null);
            Arrays.fill(before, 0, count, null);
            Arrays.fill(after, 0, count, null);
            count = 0;
        }
    }
}
