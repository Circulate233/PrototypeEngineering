package com.circulation.prototype_eng.client.preview;

import com.circulation.prototype_eng.api.client.structure.StructurePreviewModel;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;

import java.nio.ByteOrder;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;

/**
 * Only the current filtered samples can prepare or emit CPU quads; pending work never bypasses filtering.
 */
final class PreviewSampleBlockModels {
    private final Thread owner = Thread.currentThread();
    private final BiFunction<StructurePreviewModel, StructurePreviewModel.Cell, Preparation> preparations;
    private final Reference2ObjectOpenHashMap<StructurePreviewModel.Cell, CellMesh> cells = new Reference2ObjectOpenHashMap<>();
    private StructurePreviewModel model;
    private Object epoch = new Object();
    private int workCursor;
    private int[] ranges;

    PreviewSampleBlockModels(BiFunction<StructurePreviewModel, StructurePreviewModel.Cell, Preparation> preparations) {
        this.preparations = preparations;
    }

    private void requireOwner() {
        if (Thread.currentThread() != owner)
            throw new IllegalStateException("Sample models require their client owner thread");
    }

    void invalidate() {
        requireOwner();
        model = null;
        cells.clear();
        workCursor = 0;
        ranges = null;
        epoch = new Object();
    }

    /**
     * Initial cell admission, every preparation visit and every emitted quad consume this independent work budget.
     */
    List<StructureProjectionState.Sample> present(StructurePreviewModel expected, List<StructureProjectionState.Sample> samples,
                                                  int visits, BooleanSupplier current, VertexSink output) {
        requireOwner();
        if (visits < 0) throw new IllegalArgumentException("Negative sample quad work budget");
        if (model != expected) {
            invalidate();
            model = expected;
        }
        if (samples.isEmpty()) return List.of();
        var captured = epoch;
        int required = Math.multiplyExact(samples.size(), 2);
        var selected = ranges == null || ranges.length < required ? new int[required] : ranges;
        ranges = null;
        try {
            return present(expected, samples, visits, selected, () -> current.getAsBoolean() && captured == epoch, output);
        } finally {
            if (captured == epoch) ranges = selected;
        }
    }

    private List<StructureProjectionState.Sample> present(StructurePreviewModel expected, List<StructureProjectionState.Sample> samples,
                                                           int visits, int[] selected, BooleanSupplier valid, VertexSink output) {
        ObjectArrayList<StructureProjectionState.Sample> pending = null;
        int start = workCursor % samples.size();
        if (!valid.getAsBoolean()) return List.of();
        for (int visit = 0; visit < samples.size(); visit++) {
            int index = (start + visit) % samples.size();
            var sample = samples.get(index);
            selected[2 * index + 1] = 0;
            int before = visits;
            var mesh = cells.get(sample.cell());
            if (mesh == null) {
                if (visits == 0) {
                    if (pending == null) pending = new ObjectArrayList<>();
                    pending.add(sample);
                    continue;
                }
                visits--;
                var preparation = preparations.apply(expected, sample.cell());
                if (!valid.getAsBoolean()) return List.of();
                mesh = new CellMesh(preparation);
                cells.put(sample.cell(), mesh);
            }
            while (visits > 0 && mesh.preparation != null) {
                visits--;
                boolean complete = mesh.preparation.step(mesh.append);
                if (!valid.getAsBoolean()) return List.of();
                if (complete) mesh.preparation = null;
            }
            if (mesh.preparation == null && visits > 0) {
                int quads = mesh.vertices.size() / 28;
                int count = Math.min(visits, quads);
                selected[2 * index] = mesh.cursor;
                selected[2 * index + 1] = count;
                mesh.cursor += count;
                if (mesh.cursor >= quads) mesh.cursor -= quads;
                visits -= count;
            } else if (mesh.preparation != null || !mesh.vertices.isEmpty()) {
                if (pending == null) pending = new ObjectArrayList<>();
                pending.add(sample);
            }
            if (before != visits) workCursor = index + 1 == samples.size() ? 0 : index + 1;
        }
        // Work rotates for fairness. Emit each circular range in caller order, splitting at wraparound.
        for (int index = 0; index < samples.size(); index++) {
            int count = selected[2 * index + 1];
            if (count == 0) continue;
            int startQuad = selected[2 * index];
            var vertices = cells.get(samples.get(index).cell()).vertices;
            int first = Math.min(count, vertices.size() / 28 - startQuad);
            output.put(vertices.elements(), startQuad * 28, first * 28);
            if (!valid.getAsBoolean()) return List.of();
            if (first < count) {
                output.put(vertices.elements(), 0, (count - first) * 28);
                if (!valid.getAsBoolean()) return List.of();
            }
        }
        return pending == null ? List.of() : pending;
    }

    interface Preparation {
        boolean step(PreviewBlockQuadCursor.QuadSink sink);
    }

    @FunctionalInterface
    interface VertexSink {
        /** A contiguous range of complete BLOCK quads, with offset and length in ints. */
        void put(int[] vertices, int offset, int length);
    }

    private static final class CellMesh {
        final IntArrayList vertices = new IntArrayList();
        final PreviewBlockQuadCursor.QuadSink append = (_, data, offset, tint, translation) ->
            PreviewBlockVertices.append(vertices, data, offset, tint, ByteOrder.nativeOrder(), translation);
        Preparation preparation;
        int cursor;

        CellMesh(Preparation preparation) {
            this.preparation = preparation;
        }
    }
}
