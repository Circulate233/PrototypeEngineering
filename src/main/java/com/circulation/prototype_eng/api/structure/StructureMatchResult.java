package com.circulation.prototype_eng.api.structure;

import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.Nullable;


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
}
