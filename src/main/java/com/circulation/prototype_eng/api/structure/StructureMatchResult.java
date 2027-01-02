package com.circulation.prototype_eng.api.structure;

import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Complete matching outcome; unavailable facts grant no new structure publication authority.
 */
public record StructureMatchResult(StructurePredicateResult status, @Nullable StructureMatch match,
                                   @Nullable BlockPos mismatchPosition) {
    public StructureMatchResult(StructurePredicateResult status, @Nullable StructureMatch match) {
        this(status, match, null);
    }

    public StructureMatchResult {
        if (mismatchPosition != null) {
            if (status != StructurePredicateResult.MISMATCH)
                throw new IllegalArgumentException("Only mismatches have a position");
            mismatchPosition = mismatchPosition.toImmutable();
        }
    }

    public static StructureMatchResult mismatch(@Nullable BlockPos position) {
        return new StructureMatchResult(StructurePredicateResult.MISMATCH, null, position);
    }

    public static StructureMatchResult matched(StructureMatch match) {
        return new StructureMatchResult(StructurePredicateResult.MATCHED, match);
    }

    public static StructureMatchResult mismatch() {
        return new StructureMatchResult(StructurePredicateResult.MISMATCH, null);
    }

    public static StructureMatchResult unavailable() {
        return new StructureMatchResult(StructurePredicateResult.UNAVAILABLE, null);
    }

    public static boolean matchChild(MachineStructure child, StructureSnapshot snapshot, BlockPos anchor, BlockPos controller,
                                     int edge, List<StructureMatch> accepted) {
        if (child.optional()) return child.beginMatch(snapshot, anchor, controller).run().acceptChild(child, edge, accepted);
        var result = child.match(snapshot, anchor, controller);
        if (result == null) return false;
        accepted.add(result.withSkippedSiblings(edge - accepted.size()));
        return true;
    }

    public boolean acceptChild(MachineStructure child, int edge, List<StructureMatch> accepted) {
        if (status != StructurePredicateResult.MATCHED)
            return status == StructurePredicateResult.MISMATCH && child.optional();
        accepted.add(java.util.Objects.requireNonNull(match).withSkippedSiblings(edge - accepted.size()));
        return true;
    }
}
