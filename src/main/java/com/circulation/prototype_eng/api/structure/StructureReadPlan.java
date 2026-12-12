package com.circulation.prototype_eng.api.structure;

import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;

import java.util.List;

/**
 * Frozen potential reads, including optional slices and validator positions outside the pattern.
 * Planning an area is not a requirement that it be loaded: only the branches visited by a matcher
 * decide which recorded facts matter. Pattern bounds must be declared separately from sparse cells.
 * The completed lists are borrowed read-only; neither the builder nor consumers may modify them.
 * List arguments and results, including nested lists, must support constant-time indexed access.
 */
public final class StructureReadPlan {
    private final List<StructureBounds> areas;
    private final List<Read<?>> reads;

    private final ObjectOpenHashSet<BlockPos> points;
    private final List<StructureBounds> ranges;
    private final int minX, maxX, minZ, maxZ;

    private StructureReadPlan(Builder builder) {
        areas = builder.areas;
        reads = builder.reads;
        points = builder.points;
        ranges = builder.ranges;
        minX = builder.minX;
        maxX = builder.maxX;
        minZ = builder.minZ;
        maxZ = builder.maxZ;
    }

    public int minChunkX() {
        return minX >> 4;
    }

    public int maxChunkX() {
        return maxX >> 4;
    }

    public int minChunkZ() {
        return minZ >> 4;
    }

    public int maxChunkZ() {
        return maxZ >> 4;
    }

    public boolean affects(BlockPos position) {
        if (position.getX() < minX || position.getX() > maxX || position.getZ() < minZ || position.getZ() > maxZ) return false;
        if (points.contains(position)) return true;
        for (int i = 0; i < ranges.size(); i++) {
            var range = ranges.get(i);
            if (position.getX() >= range.min().getX() && position.getX() <= range.max().getX()
                && position.getY() >= range.min().getY() && position.getY() <= range.max().getY()
                && position.getZ() >= range.min().getZ() && position.getZ() <= range.max().getZ()) return true;
        }
        return false;
    }

    public List<StructureBounds> areas() {
        return areas;
    }

    public List<Read<?>> reads() {
        return reads;
    }

    int pointCount() {
        return points.size();
    }

    public record Read<T>(BlockPos position, StructureQuery<T> query) {
        public Read {
            position = position.toImmutable();
        }
    }

    public static final class Builder {
        private final ObjectOpenHashSet<BlockPos> points = new ObjectOpenHashSet<>();
        private final ObjectArrayList<StructureBounds> ranges = new ObjectArrayList<>();
        private final ObjectOpenHashSet<StructureBounds> uniqueRanges = new ObjectOpenHashSet<>(1);
        private final ObjectArrayList<StructureBounds> areas = new ObjectArrayList<>();
        private final ObjectOpenHashSet<Read<?>> uniqueReads = new ObjectOpenHashSet<>();
        private final ObjectArrayList<Read<?>> reads = new ObjectArrayList<>();
        private final Object2ObjectOpenHashMap<ResourceLocation, StructureQuery<?>> types = new Object2ObjectOpenHashMap<>(2);
        private int minX = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        private int maxX = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;

        public Builder area(StructureBounds bounds) {
            if (bounds.min().equals(bounds.max())) {
                if (points.add(bounds.min())) include(bounds);
            } else if (uniqueRanges.add(bounds)) {
                include(bounds);
                ranges.add(bounds);
            }
            return this;
        }

        void point(BlockPos position) {
            var immutable = position.toImmutable();
            if (points.add(immutable)) include(StructureBounds.at(immutable));
        }

        private void include(StructureBounds bounds) {
            areas.add(bounds);
            minX = Math.min(minX, bounds.min().getX());
            maxX = Math.max(maxX, bounds.max().getX());
            minZ = Math.min(minZ, bounds.min().getZ());
            maxZ = Math.max(maxZ, bounds.max().getZ());
        }

        public <T> Builder read(BlockPos position, StructureQuery<T> query) {
            read(new Read<>(position, query));
            return this;
        }

        void read(Read<?> request) {
            var query = request.query();
            var previous = types.putIfAbsent(query.id(), query);
            if (previous != null && previous != query) {
                throw new IllegalArgumentException("Different structure queries share ID: " + query.id());
            }
            if (!uniqueReads.add(request)) return;
            point(request.position());
            reads.add(request);
        }

        public StructureReadPlan build() {
            return new StructureReadPlan(this);
        }

        /**
         * Transfers the completed lists. Do not use this builder again or mutate the published lists.
         */
        public StructureOperation<StructureReadPlan> beginBuild() {
            return StructureOperation.call(this::build);
        }
    }
}
