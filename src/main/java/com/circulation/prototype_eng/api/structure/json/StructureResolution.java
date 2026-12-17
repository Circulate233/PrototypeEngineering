package com.circulation.prototype_eng.api.structure.json;

import org.jetbrains.annotations.Nullable;

public final class StructureResolution implements AutoCloseable {
    private static final ThreadLocal<StructureResolution> CURRENT = new ThreadLocal<>();
    private final StructureResolution previous;
    private final StructureBlockResolver blocks;
    private final boolean owner;

    private StructureResolution(StructureBlockResolver blocks) {
        previous = CURRENT.get();
        this.blocks = blocks;
        boolean nested = false;
        for (var scope = previous; scope != null; scope = scope.previous) {
            if (scope.blocks == blocks) {
                nested = true;
                break;
            }
        }
        owner = !nested;
        CURRENT.set(this);
    }

    public static StructureResolution open(StructureBlockResolver blocks) {
        return new StructureResolution(blocks);
    }

    public static @Nullable StructureBlockResolver current() {
        var scope = CURRENT.get();
        return scope == null ? null : scope.blocks;
    }

    @Override
    public void close() {
        try {
            if (owner && blocks != null) blocks.resolutionFinished();
        } finally {
            if (previous == null) CURRENT.remove();
            else CURRENT.set(previous);
        }
    }
}
