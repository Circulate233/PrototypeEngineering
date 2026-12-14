package com.circulation.prototype_eng.structure;

import com.circulation.prototype_eng.api.machine.lifecycle.MachineLifecycleHost;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeWorkBudget;
import com.circulation.prototype_eng.api.structure.StructureBounds;
import com.circulation.prototype_eng.api.structure.StructureOperation;
import com.circulation.prototype_eng.api.structure.StructureQuery;
import com.circulation.prototype_eng.api.structure.StructureReadSource;
import com.circulation.prototype_eng.api.structure.StructureReadWindow;
import com.circulation.prototype_eng.util.BlockPos2ObjectMap;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.gen.ChunkProviderServer;
import org.jetbrains.annotations.Nullable;


/**
 * Real world adapter; only this capture phase calls world/TE/capability methods.
 */
@SuppressWarnings("unused") // Public adapter for structure hosts; actual controller scheduling is separate.
public final class WorldStructureSource implements StructureReadSource {
    private final MachineLifecycleHost host;
    private final BlockPos.MutableBlockPos column = new BlockPos.MutableBlockPos();

    public WorldStructureSource(MachineLifecycleHost host) {
        this.host = host;
    }

    @Override
    public void requireServerThread() {
        host.requireServerThread();
    }

    @Override
    public boolean isAreaLoaded(StructureBounds bounds) {
        requireServerThread();
        var world = host.world();
        var min = bounds.min();
        var max = bounds.max();
        if (min == max) return isLoaded(world, min);
        var sample = sampleHeight(bounds);
        if (!inBuildHeight(world, sample)) return false;
        for (int x = min.getX() >> 4; x <= max.getX() >> 4; x++) {
            for (int z = min.getZ() >> 4; z <= max.getZ() >> 4; z++) {
                if (!world.isBlockLoaded(column.setPos(x << 4, sample.getY(), z << 4), false)) return false;
            }
        }
        return true;
    }

    public static boolean inBuildHeight(World world, BlockPos pos) {
        return BlockPos2ObjectMap.canPackY(pos.getY()) && !world.isOutsideBuildHeight(pos);
    }

    public static boolean isLoaded(World world, BlockPos pos) {
        return inBuildHeight(world, pos) && world.isBlockLoaded(pos, false);
    }

    // A continuous build interval intersects the area iff its layer nearest the controller is valid.
    private BlockPos sampleHeight(StructureBounds bounds) {
        if (bounds.min().getY() == bounds.max().getY()) return bounds.min();
        var controller = host.identity().controllerPos();
        if (controller.getY() < bounds.min().getY()) return bounds.min();
        return controller.getY() > bounds.max().getY() ? bounds.max() : controller;
    }

    @Override
    public <T> T read(StructureQuery<T> query, BlockPos position) {
        requireServerThread();
        return query.capture(host.world(), position);
    }

    /**
     * Explicit native adapter selection; never used to infer an unknown source or host override.
     * Provider lookup stays on the owner and neither loads chunks nor changes unloadQueued.
     * The resulting block callback is consumed only while that owner physically joins its worker.
     */
    @Nullable
    public <T> StructureReadWindow<T> beginNativeWorkerRead(StructureQuery<T> query, BlockPos position) {
        requireServerThread();
        var immutable = position.toImmutable();
        var world = host.world();
        if (!inBuildHeight(world, immutable)) return null;
        var provider = world.getChunkProvider();
        if (!query.supportsWorkerBlocks() || !(provider instanceof ChunkProviderServer chunks))
            return StructureReadSource.super.beginWorkerRead(query, immutable);
        var chunk = chunks.loadedChunks.get(ChunkPos.asLong(immutable.getX() >> 4, immutable.getZ() >> 4));
        if (chunk == null || !chunk.isLoaded()) return null;
        return query.beginWorkerCapture(chunk::getBlockState, immutable);
    }

    @SuppressWarnings("ReturnOfInnerClass") // The retained cursor owns only native owner-side column preparation.
    public StructureOperation<Boolean> beginNativeAreaRead(StructureBounds bounds) {
        requireServerThread();
        return new StructureOperation<>() {
            private int x = bounds.min().getX() >> 4;
            private int z = bounds.min().getZ() >> 4;

            @Override
            public boolean advance(RecipeWorkBudget work) {
                requireServerThread();
                if (complete()) return true;
                if (!work.take()) return false;
                var world = host.world();
                if (bounds.min() == bounds.max()) {
                    finish(isLoaded(world, bounds.min()));
                    return true;
                }
                var sample = sampleHeight(bounds);
                if (!inBuildHeight(world, sample)) {
                    finish(false);
                    return true;
                }
                do {
                    if (!world.isBlockLoaded(column.setPos(x << 4, sample.getY(), z << 4), false)) {
                        finish(false);
                        return true;
                    }
                    if (z == bounds.max().getZ() >> 4) {
                        z = bounds.min().getZ() >> 4;
                        if (++x > bounds.max().getX() >> 4) {
                            finish(true);
                            return true;
                        }
                    } else z++;
                } while (work.take());
                return false;
            }
        };
    }
}
