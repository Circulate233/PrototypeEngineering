package com.circulation.prototype_eng.api.structure;

import com.circulation.prototype_eng.api.machine.component.MachineHatches;
import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.Nullable;


/**
 * Complete server-side candidate: the matched tree and hatch bindings must describe the same attempt.
 */
public record StructureAssembly(@Nullable StructureMatch match, @Nullable MachineHatches hatches,
                                StructureComponents components, @Nullable BlockPos mismatchPosition) {
    /**
     * A completed current match proved the structure absent, distinct from an obsolete candidate.
     */
    public static final StructureAssembly UNFORMED = new StructureAssembly(null, null);

    public StructureAssembly(@Nullable StructureMatch match, @Nullable MachineHatches hatches, StructureComponents components) {
        this(match, hatches, components, null);
    }

    public StructureAssembly(@Nullable StructureMatch match, @Nullable MachineHatches hatches) {
        this(match, hatches, StructureComponents.EMPTY);
    }

    public StructureAssembly {
        if (mismatchPosition != null) {
            if (match != null) throw new IllegalArgumentException("Formed structures cannot have a mismatch");
            mismatchPosition = mismatchPosition.toImmutable();
        }
        if ((match == null) != (hatches == null)) {
            throw new IllegalArgumentException("Structure tree and hatches must be installed together");
        }
        if (match == null && !components.bindings().isEmpty()) {
            throw new IllegalArgumentException("Unformed structure cannot have ports");
        }
    }

    public static StructureAssembly unformed(@Nullable BlockPos position) {
        return new StructureAssembly(null, null, StructureComponents.EMPTY, position);
    }
}
