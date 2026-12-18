package com.circulation.prototype_eng.client.preview;

import com.circulation.prototype_eng.api.client.structure.StructurePreviewModel;
import com.circulation.prototype_eng.api.client.structure.StructurePreviews;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Incremental presentation state; the native adapter supplies only observations on the client thread.
 */
public final class StructureProjectionState {
    private final StructurePreviews previews;
    @Nullable
    private Object world;
    @Nullable
    private StructurePreviews.Projection intent;
    @Nullable
    private StructurePreviews.Request request;
    @Nullable
    private StructurePreviewModel model;
    private static final Status[] NO_OBSERVATIONS = new Status[0];
    private Status[] statuses = NO_OBSERVATIONS;
    private int scanCursor;
    private boolean sweepMatched = true;
    private int admitted;

    public StructureProjectionState(StructurePreviews previews) {
        this.previews = previews;
    }

    private static BlockPos add(BlockPos left, BlockPos right) {
        return new BlockPos(Math.addExact(left.getX(), right.getX()), Math.addExact(left.getY(), right.getY()), Math.addExact(left.getZ(), right.getZ()));
    }

    public void tick(@Nullable Object currentWorld, Observer observer) {
        if (previews.closed()) {
            clear();
            return;
        }
        var nextIntent = previews.projection();
        try {
            advance(currentWorld, nextIntent, observer);
        } catch (RuntimeException failure) {
            cancelFailedProjection(nextIntent);
            throw failure;
        }
    }

    @SuppressWarnings("DataFlowIssue") // FAILED is published together with the request failure.
    private void advance(@Nullable Object currentWorld, @Nullable StructurePreviews.Projection nextIntent, Observer observer) {
        if (world != null && world != currentWorld) {
            previews.stopProjection();
            clear();
            return;
        }
        world = currentWorld;
        if (currentWorld == null || nextIntent == null) {
            clearModel();
            intent = nextIntent;
            return;
        }
        var nextRequest = previews.request(nextIntent.id(), nextIntent.settings());
        if (nextRequest == null) {
            previews.stopProjection();
            clear();
            return;
        }
        if (nextIntent != intent || nextRequest != request) {
            clearModel();
            intent = nextIntent;
            request = nextRequest;
        }
        if (nextRequest.state() == StructurePreviews.State.FAILED) throw nextRequest.failure();
        nextRequest.advance(nextIntent.options().expansionStepsPerTick());
        var completed = nextRequest.model();
        if (completed == null) {
            clearObservations();
            model = null;
            return;
        }
        if (completed != model) {
            model = completed;
            statuses = new Status[model.cells().size()];
            scanCursor = 0;
            sweepMatched = true;
            admitted = 0;
        }
        if (completed.cells().isEmpty() && nextIntent.options().hideDisplayedMatches()) {
            previews.stopProjection();
            clear();
            return;
        }
        int visits = Math.min(nextIntent.options().scanChecksPerTick(), completed.cells().size());
        for (int i = 0; i < visits; i++) {
            var cell = completed.cells().get(scanCursor);
            var observed = observer.observe(completed, cell, add(nextIntent.anchor(), cell.position()));
            statuses[scanCursor] = observed;
            sweepMatched &= cell.position().equals(BlockPos.ORIGIN) || observed == Status.DISPLAY_MATCH;
            scanCursor = scanCursor + 1 == completed.cells().size() ? 0 : scanCursor + 1;
            if (scanCursor == 0) {
                if (sweepMatched && nextIntent.options().hideDisplayedMatches()) {
                    previews.stopProjection();
                    clear();
                    return;
                }
                sweepMatched = true;
            }
        }
    }

    void cancelFailedProjection(@Nullable StructurePreviews.Projection expectedIntent) {
        if (previews.closed() || previews.projection() != expectedIntent) return;
        previews.stopProjection();
        clear();
    }

    public List<Sample> frame(Object currentWorld) {
        var current = frameModel(currentWorld);
        if (current == null) return List.of();
        admitted += Math.min(intent.options().renderVisitsPerFrame(), current.cells().size() - admitted);
        var samples = new ObjectArrayList<Sample>(admitted);
        for (int i = 0; i < admitted; i++) {
            var cell = current.cells().get(i);
            if (visible(i)) samples.add(new Sample(cell, add(intent.anchor(), cell.position()),
                statuses[i] == null ? Status.UNKNOWN : statuses[i]));
        }
        return samples;
    }

    boolean visible(int index) {
        var options = intent.options();
        return (!options.hideDisplayedMatches() || statuses[index] != Status.DISPLAY_MATCH)
            && (options.layer() == null || options.layer().includes(model.cells().get(index)));
    }

    @Nullable StructurePreviewModel frameModel(Object currentWorld) {
        return !previews.closed() && currentWorld == world && intent != null && intent == previews.projection()
            && model != null && previews.current(model) ? model : null;
    }

    public void clear() {
        world = null;
        intent = null;
        clearModel();
    }

    private void clearModel() {
        request = null;
        model = null;
        clearObservations();
    }

    private void clearObservations() {
        statuses = NO_OBSERVATIONS;
        scanCursor = 0;
        sweepMatched = true;
        admitted = 0;
    }

    /**
     * These statuses compare display choices only and never grant formation/execution authority.
     */
    public enum Status {DISPLAY_MATCH, MISSING, DIFFERENT, UNLOADED, UNKNOWN}

    /**
     * Reads the captured model and world on the client thread without changing projection state.
     */
    @FunctionalInterface
    public interface Observer {
        Status observe(StructurePreviewModel model, StructurePreviewModel.Cell cell, BlockPos position);
    }

    public record Sample(StructurePreviewModel.Cell cell, BlockPos position, Status status) {
    }
}
