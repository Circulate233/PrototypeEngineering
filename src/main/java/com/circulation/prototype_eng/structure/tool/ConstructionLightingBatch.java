package com.circulation.prototype_eng.structure.tool;

import com.circulation.prototype_eng.PrototypeEngineering;
import it.unimi.dsi.fastutil.longs.LongArrays;
import it.unimi.dsi.fastutil.objects.ObjectArrays;
import it.unimi.dsi.fastutil.objects.Reference2ObjectLinkedOpenHashMap;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.util.Constants;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.BitSet;

final class ConstructionLightingBatch {
    private final Reference2ObjectLinkedOpenHashMap<Chunk, Lights> lighting = new Reference2ObjectLinkedOpenHashMap<>();
    private final Reference2ObjectLinkedOpenHashMap<Chunk, Notifications> notifications = new Reference2ObjectLinkedOpenHashMap<>();
    private final ArrayDeque<Lights> freeLights = new ArrayDeque<>();
    private final ArrayDeque<Notifications> freeNotifications = new ArrayDeque<>();
    private final ArrayDeque<int[]> freePages = new ArrayDeque<>();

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
                            world.markAndNotifyBlock(pos, chunk, updates.before[i], state, Constants.BlockFlags.DEFAULT);
                    } catch (RuntimeException failure) {
                        PrototypeEngineering.LOGGER.error("Construction notification failed at {} in dimension {}", pos, world.provider.getDimension(), failure);
                    }
                }
            }
            updates.clear();
            freeNotifications.addLast(updates);
        }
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
        freeLights.clear();
        freeNotifications.clear();
        freePages.clear();
    }

    // Each batch belongs to one loaded chunk. Construction targets are within the 1.12 build height.
    private static int localIndex(BlockPos pos) {
        return (pos.getY() << 8) | ((pos.getZ() & 15) << 4) | (pos.getX() & 15);
    }

    private static final class Lights {
        @Nullable Chunk chunk;
        int count;
        final BitSet seen = new BitSet();
        BlockPos[] positions = new BlockPos[16];
        long[] before = new long[positions.length];

        void add(BlockPos pos, long properties) {
            int index = localIndex(pos);
            if (seen.get(index)) return;
            seen.set(index);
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

    private final class Notifications {
        @Nullable Chunk chunk;
        int count;
        // Each page covers 8 x 4 x 8 cells. Only touched pages need storage.
        final int[][] pages = new int[256][];
        int size;
        BlockPos[] positions = new BlockPos[16];
        IBlockState[] before = new IBlockState[positions.length];
        IBlockState[] after = new IBlockState[positions.length];

        void add(BlockPos pos, IBlockState previous, IBlockState state) {
            int x = pos.getX() & 15;
            int z = pos.getZ() & 15;
            int y = pos.getY();
            int page = (y & ~3) | ((z >> 3) << 1) | (x >> 3);
            int slot = ((y & 3) << 6) | ((z & 7) << 3) | (x & 7);
            int[] indices = pages[page];
            if (indices == null) {
                indices = freePages.pollLast();
                if (indices == null) indices = new int[256];
                pages[page] = indices;
            }
            int index = indices[slot] - 1;
            if (index < 0) {
                if (count == positions.length) {
                    positions = ObjectArrays.grow(positions, count + 1);
                    before = ObjectArrays.grow(before, count + 1);
                    after = ObjectArrays.grow(after, count + 1);
                }
                indices[slot] = count + 1;
                size++;
                positions[count] = pos.toImmutable();
                before[count] = previous;
                after[count++] = state;
            } else if (before[index] == state) {
                // Rewriting a reverted coordinate must append a new notification in source order.
                indices[slot] = 0;
                size--;
                positions[index] = null;
            } else after[index] = state;
        }

        void clear() {
            for (int i = 0; i < pages.length; i++) {
                var indices = pages[i];
                if (indices == null) continue;
                Arrays.fill(indices, 0);
                freePages.addLast(indices);
                pages[i] = null;
            }
            chunk = null;
            size = 0;
            Arrays.fill(positions, 0, count, null);
            Arrays.fill(before, 0, count, null);
            Arrays.fill(after, 0, count, null);
            count = 0;
        }
    }
}
