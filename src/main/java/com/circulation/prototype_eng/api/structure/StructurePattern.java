package com.circulation.prototype_eng.api.structure;

import com.circulation.prototype_eng.api.recipe.requirement.RecipeWorkBudget;
import com.circulation.prototype_eng.util.BlockPos2ObjectMap;
import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Immutable sparse PM pattern. Loaded-area checks include gaps between its min/max positions.
 * The supplied position map is borrowed for the pattern's lifetime and must not be modified.
 */
public final class StructurePattern {
    private final BlockPos2ObjectMap<StructurePredicate> blocks;
    private final StructureBounds bounds;
    private final boolean planReusable;
    private volatile BlockPos2ObjectMap<StructureDisplay> displays;

    public StructurePattern(BlockPos2ObjectMap<StructurePredicate> blocks) {
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        boolean reusable = true;
        for (var entries = blocks.fastIterator(); entries.hasNext(); ) {
            var entry = entries.next();
            long pos = entry.getLongKey();
            int x = BlockPos2ObjectMap.unpackX(pos), y = BlockPos2ObjectMap.unpackY(pos), z = BlockPos2ObjectMap.unpackZ(pos);
            var predicate = entry.getValue();
            reusable = reusable && predicate.planReusable();
            minX = Math.min(minX, x);
            minY = Math.min(minY, y);
            minZ = Math.min(minZ, z);
            maxX = Math.max(maxX, x);
            maxY = Math.max(maxY, y);
            maxZ = Math.max(maxZ, z);
        }
        this.blocks = blocks;
        planReusable = reusable;
        bounds = blocks.isEmpty() ? StructureBounds.at(BlockPos.ORIGIN)
            : new StructureBounds(new BlockPos(minX, minY, minZ), new BlockPos(maxX, maxY, maxZ));
    }

    private StructurePattern(BlockPos2ObjectMap<StructurePredicate> owned, StructureBounds bounds, boolean planReusable) {
        blocks = owned;
        this.bounds = bounds;
        this.planReusable = planReusable;
    }

    /**
     * Exact lattice arithmetic; invalid world/definition coordinates must not silently wrap.
     */
    public static BlockPos add(BlockPos first, BlockPos second) {
        return new BlockPos(Math.addExact(first.getX(), second.getX()), Math.addExact(first.getY(), second.getY()), Math.addExact(first.getZ(), second.getZ()));
    }

    /**
     * Adds an already packed relative position without a temporary decoded BlockPos.
     */
    public static BlockPos add(BlockPos origin, long offset) {
        return new BlockPos(Math.addExact(origin.getX(), BlockPos2ObjectMap.unpackX(offset)),
            Math.addExact(origin.getY(), BlockPos2ObjectMap.unpackY(offset)), Math.addExact(origin.getZ(), BlockPos2ObjectMap.unpackZ(offset)));
    }

    public boolean planReusable() {
        return planReusable;
    }

    public BlockPos2ObjectMap<StructurePredicate> blocks() {
        return blocks;
    }

    /**
     * Lazy freezing is deliberately separate from matching and cooperative transformation.
     */
    public BlockPos2ObjectMap<StructureDisplay> displays() {
        var result = displays;
        if (result != null) return result;
        synchronized (this) {
            result = displays;
            if (result == null) {
                var copy = new BlockPos2ObjectMap<StructureDisplay>();
                for (var entries = blocks.fastIterator(); entries.hasNext(); ) {
                    var entry = entries.next();
                    var display = entry.getValue().display();
                    if (display != null) copy.put(entry.getLongKey(), display);
                }
                result = copy;
                displays = result;
            }
        }
        return result;
    }

    public StructureBounds bounds() {
        return bounds;
    }

    public StructurePattern transform(StructureTransform rotation) {
        return beginTransform(rotation).run();
    }

    @SuppressWarnings("ReturnOfInnerClass") // The cursor retains only its immutable pattern definition.
    public StructureOperation<StructurePattern> beginTransform(StructureTransform rotation) {
        var iterator = blocks.fastIterator();
        return new StructureOperation<>() {
            private final BlockPos2ObjectMap<StructurePredicate> transformed = new BlockPos2ObjectMap<>(blocks.size());
            @Nullable
            private BlockPos position;
            @Nullable
            private StructureOperation<StructurePredicate> predicate;
            private int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
            private int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
            private boolean reusable = planReusable;

            @Override
            @SuppressWarnings("DataFlowIssue")
            // The pending predicate is created together with its transformed position.
            public boolean advance(RecipeWorkBudget work) {
                if (complete()) return true;
                while (predicate != null || iterator.hasNext()) {
                    if (predicate == null) {
                        if (!work.take()) return false;
                        var entry = iterator.next();
                        position = rotation.apply(entry.getLongKey());
                        if (!BlockPos2ObjectMap.canPackY(position.getY()))
                            throw new IllegalArgumentException("Transformed position exceeds the packed BlockPos height: " + position);
                        predicate = entry.getValue().beginTransform(rotation);
                    }
                    if (!predicate.advance(work)) return false;
                    var actual = position;
                    if (transformed.putIfAbsent(actual, predicate.result()) != null)
                        throw new IllegalArgumentException("Duplicate transformed structure position: " + actual);
                    reusable = reusable && predicate.result().planReusable();
                    minX = Math.min(minX, actual.getX());
                    minY = Math.min(minY, actual.getY());
                    minZ = Math.min(minZ, actual.getZ());
                    maxX = Math.max(maxX, actual.getX());
                    maxY = Math.max(maxY, actual.getY());
                    maxZ = Math.max(maxZ, actual.getZ());
                    predicate = null;
                }
                if (!work.take()) return false;
                var actualBounds = transformed.isEmpty() ? StructureBounds.at(BlockPos.ORIGIN)
                    : new StructureBounds(new BlockPos(minX, minY, minZ), new BlockPos(maxX, maxY, maxZ));
                finish(new StructurePattern(transformed, actualBounds, reusable));
                return true;
            }
        };
    }

    public void collectReads(StructureReadPlan.Builder plan, BlockPos origin, BlockPos controller) {
        beginCollectReads(plan, origin, controller).run();
    }

    @SuppressWarnings("ReturnOfInnerClass") // The cursor retains only its immutable pattern definition.
    public StructureOperation<@Nullable Void> beginCollectReads(StructureReadPlan.Builder plan, BlockPos origin, BlockPos controller) {
        var iterator = blocks.fastIterator();
        return new StructureOperation<>() {
            private boolean area;
            private StructurePredicates.SingleRead single;
            private BlockPos position;
            @Nullable
            private StructureOperation<@Nullable Void> predicate;

            @Override
            public boolean advance(RecipeWorkBudget work) {
                if (complete()) return true;
                if (!area) {
                    if (!work.take()) return false;
                    plan.area(at(origin));
                    area = true;
                }
                while (single != null || predicate != null || iterator.hasNext()) {
                    if (single == null && predicate == null) {
                        if (!work.take()) return false;
                        var entry = iterator.next();
                        position = add(origin, entry.getLongKey());
                        if (position.equals(controller)) continue;
                        if (entry.getValue() instanceof StructurePredicates.SingleRead cell) single = cell;
                        else predicate = entry.getValue().beginCollectReads(plan, position, controller);
                    }
                    if (single != null) {
                        if (!work.take()) return false;
                        single.collectReads(plan, position);
                        single = null;
                    } else {
                        if (!predicate.advance(work)) return false;
                        predicate = null;
                    }
                }
                finish(null);
                return true;
            }
        };
    }

    public boolean matches(StructureSnapshot snapshot, BlockPos origin, BlockPos controller) {
        return beginMatch(snapshot, origin, controller).run() == StructurePredicateResult.MATCHED;
    }

    @SuppressWarnings("ReturnOfInnerClass") // The cursor retains only its immutable pattern definition.
    public StructureOperation<StructurePredicateResult> beginMatch(StructureSnapshot snapshot, BlockPos origin, BlockPos controller) {
        var detailed = beginDetailedMatch(snapshot, origin, controller);
        return new StructureOperation<>() {
            @Override
            public boolean advance(RecipeWorkBudget work) {
                if (complete()) return true;
                if (!detailed.advance(work)) return false;
                finish(detailed.result().status());
                return true;
            }
        };
    }

    public StructureOperation<CheckResult> beginDetailedMatch(StructureSnapshot snapshot, BlockPos origin, BlockPos controller) {
        return beginDetailedMatch(snapshot, origin, controller, null);
    }

    /**
     * Appends accepted positions in pattern order, excluding the controller. The caller owns this
     * scratch list and may publish it only after the whole pattern matches.
     */
    @SuppressWarnings("ReturnOfInnerClass") // Each attempt owns its iterator and any suspended predicate.
    public StructureOperation<CheckResult> beginDetailedMatch(StructureSnapshot snapshot, BlockPos origin, BlockPos controller,
                                                               @Nullable List<BlockPos> accepted) {
        var iterator = blocks.fastIterator();
        return new StructureOperation<>() {
            private boolean area;
            private BlockPos position;
            private StructurePredicates.SingleRead single;
            @Nullable
            private StructureOperation<StructurePredicateResult> predicate;

            @Override
            public boolean advance(RecipeWorkBudget work) {
                if (complete()) return true;
                if (!area) {
                    if (!work.take()) return false;
                    if (!snapshot.isAreaLoaded(at(origin))) {
                        finish(CheckResult.UNAVAILABLE);
                        return true;
                    }
                    area = true;
                }
                while (single != null || predicate != null || iterator.hasNext()) {
                    if (single == null && predicate == null) {
                        if (!work.take()) return false;
                        var entry = iterator.next();
                        position = add(origin, entry.getLongKey());
                        if (position.equals(controller)) continue;
                        if (entry.getValue() instanceof StructurePredicates.SingleRead cell) single = cell;
                        else predicate = entry.getValue().beginMatch(snapshot, position, controller);
                    }
                    StructurePredicateResult outcome;
                    if (single != null) {
                        if (!work.take()) return false;
                        if (!snapshot.isPointLoaded(position)) {
                            finish(CheckResult.UNAVAILABLE);
                            return true;
                        }
                        outcome = single.matchesLoaded(snapshot, position) ? StructurePredicateResult.MATCHED : StructurePredicateResult.MISMATCH;
                        single = null;
                    } else {
                        if (!predicate.advance(work)) return false;
                        outcome = predicate.result();
                        predicate = null;
                    }
                    if (outcome != StructurePredicateResult.MATCHED) {
                        finish(outcome == StructurePredicateResult.UNAVAILABLE ? CheckResult.UNAVAILABLE : new CheckResult(outcome, position));
                        return true;
                    }
                    if (accepted != null) accepted.add(position);
                }
                finish(CheckResult.MATCHED);
                return true;
            }
        };
    }

    public StructureBounds at(BlockPos origin) {
        return new StructureBounds(add(origin, bounds.min()), add(origin, bounds.max()));
    }

    public record CheckResult(StructurePredicateResult status, @Nullable BlockPos mismatchPosition) {
        private static final CheckResult MATCHED = new CheckResult(StructurePredicateResult.MATCHED, null);
        private static final CheckResult UNAVAILABLE = new CheckResult(StructurePredicateResult.UNAVAILABLE, null);

        public CheckResult {
            if (mismatchPosition != null) mismatchPosition = mismatchPosition.toImmutable();
        }
    }
}
