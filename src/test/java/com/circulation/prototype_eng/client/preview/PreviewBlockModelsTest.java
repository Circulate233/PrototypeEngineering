package com.circulation.prototype_eng.client.preview;

import ae2.api.orientation.BlockOrientation;
import com.circulation.prototype_eng.api.client.structure.ClientStructureCatalog;
import com.circulation.prototype_eng.api.client.structure.StructurePreviewModel;
import com.circulation.prototype_eng.api.client.structure.StructurePreviewPath;
import com.circulation.prototype_eng.api.client.structure.StructurePreviewSettings;
import com.circulation.prototype_eng.api.client.structure.StructurePreviews;
import com.circulation.prototype_eng.api.client.structure.StructureProjectionOptions;
import com.circulation.prototype_eng.api.structure.StructureBounds;
import com.circulation.prototype_eng.api.structure.StructureCatalogView;
import com.circulation.prototype_eng.api.structure.StructurePreviewProvider;
import com.circulation.prototype_eng.util.BlockPos2ObjectMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import org.junit.jupiter.api.Test;
import org.lwjgl.opengl.GL11;

import java.nio.ByteOrder;
import java.util.List;
import java.util.Set;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Exercises the actual cache continuation and ownership logic through its package-local model/GL seam.
 */
@SuppressWarnings("resource") // Baker ownership transfers to the cache; each test asserts its exact single close.
class PreviewBlockModelsTest {
    private static final ResourceLocation ID = new ResourceLocation("block_models_test", "root");

    private static int[] sampleQuad(int value) {
        var data = new int[28];
        data[0] = value;
        return data;
    }

    private static StructurePreviewModel model(BlockPos... positions) {
        var node = new StructureCatalogView.Node(ID, BlockOrientation.NORTH_UP, false, StructurePreviewProvider.Kind.TEMPLATE, BlockPos.ORIGIN, 1, 1, BlockPos.ORIGIN, List.of(positions), IntList.of());
        var view = new StructureCatalogView(UUID.randomUUID(), 0, List.of(node), Map.of(ID, new StructureCatalogView.Entry(0, null, BlockPos2ObjectMap.emptyMap())));
        var builder = new StructurePreviewModel.Builder(view, ID, new StructurePreviewSettings(BlockOrientation.NORTH_UP));
        for (var position : positions)
            builder.addCell(new StructurePreviewModel.Cell(position, StructurePreviewPath.ROOT, 0, 0, null, false));
        return builder.freeze(new StructureBounds(BlockPos.ORIGIN, BlockPos.ORIGIN));
    }

    private static PreviewBlockModelCache.Ready complete(PreviewBlockModelCache cache, StructurePreviewModel model) {
        PreviewBlockModelCache.Ready ready = null;
        for (int i = 0; ready == null && i < 1000; i++) ready = cache.advance(model, 1);
        assertNotNull(ready);
        return ready;
    }

    @Test
    void negativeChunksFourLayersAndBuildVisitsResumeWithoutDoingUnboundedWork() {
        var input = model(new BlockPos(-17, 0, -1), new BlockPos(-16, 0, -1), new BlockPos(0, 0, 0));
        var bakers = new ObjectArrayList<RecordingBaker>();
        try (var cache = new PreviewBlockModelCache(_ -> true, () -> {
            var baker = new RecordingBaker();
            bakers.add(baker);
            return baker;
        }, 8)) {
            assertNull(cache.advance(input, 3));
            assertTrue(bakers.isEmpty()); // only three grouping visits
            assertNull(cache.advance(input, 1));
            assertEquals(1, bakers.size());
            assertTrue(bakers.getFirst().cells.isEmpty());
            assertNull(cache.advance(input, 1));
            assertEquals(List.of(input.cells().getFirst()), bakers.getFirst().cells);
            assertNull(cache.advance(input, 1));
            assertEquals(List.of(0), bakers.getFirst().uploads);
            var ready = complete(cache, input);
            assertEquals(List.of(new PreviewBlockModelCache.ChunkKey(-2, 0, -1), new PreviewBlockModelCache.ChunkKey(-1, 0, -1),
                new PreviewBlockModelCache.ChunkKey(0, 0, 0)), ready.chunks().stream().map(chunk -> chunk.key).toList());
            for (var baker : bakers) {
                assertEquals(List.of(0, 1, 2, 3), baker.uploads);
                assertEquals(1, baker.closes);
            }
        }
        for (var baker : bakers) for (var mesh : baker.meshes) assertEquals(1, mesh.closes);
    }

    @Test
    void admittedChunksRemainVisibleWhileDistantChunksAreCulled() {
        var input = model(new BlockPos(-1, 0, 0), new BlockPos(0, 0, 0), new BlockPos(1600, 0, 0));
        var index = new int[1];
        try (var cache = new PreviewBlockModelCache(_ -> true, () -> {
            var baker = new RecordingBaker();
            baker.empty = index[0]++ == 0;
            return baker;
        }, 8)) {
            var ready = complete(cache, input);
            assertTrue(cache.select(ready, 1, BlockPos.ORIGIN, 0, 0, 0, 10).isEmpty());
            for (int frame = 0; frame < 5; frame++) {
                var visible = cache.select(ready, 1, BlockPos.ORIGIN, 0, 0, 0, 10);
                assertEquals(List.of(0), visible.stream().map(chunk -> chunk.key.x()).toList());
            }
            assertEquals(100, cache.select(ready, 1, BlockPos.ORIGIN, 1600, 0, 0, 10).getFirst().key.x());
        }
    }

    @Test
    void aCellWithPendingLayerQuadWorkRemainsAtItsCursorAcrossBudgetYields() {
        var input = model(BlockPos.ORIGIN, new BlockPos(1, 0, 0));
        var baker = new RecordingBaker();
        baker.appendRemainder = 2;
        try (var cache = new PreviewBlockModelCache(_ -> true, () -> baker, 8)) {
            assertNull(cache.advance(input, 3));
            assertTrue(baker.cells.isEmpty()); // grouping + open chunk
            assertNull(cache.advance(input, 2));
            assertEquals(List.of(input.cells().getFirst(), input.cells().getFirst()), baker.cells);
            assertTrue(baker.uploads.isEmpty());
            assertNull(cache.advance(input, 1));
            assertSame(input.cells().getFirst(), baker.cells.getLast());
            assertNull(cache.advance(input, 1));
            assertSame(input.cells().getLast(), baker.cells.getLast());
            assertNull(cache.advance(input, 1));
            assertEquals(List.of(0), baker.uploads);
            complete(cache, input);
        }
    }

    @Test
    void projectionKeepsCompletedChunksVisibleWhileLaterChunksAreBeingBaked() {
        var model = model(BlockPos.ORIGIN, new BlockPos(32, 0, 0));
        try (var cache = new PreviewBlockModelCache(_ -> true, RecordingBaker::new, 8)) {
            PreviewBlockModelCache.Ready first = null;
            for (int i = 0; i < 100 && first == null; i++) first = cache.advance(model, 1, true);
            assertNotNull(first);
            assertEquals(1, first.chunks().size());
            var chunk = first.chunks().getFirst();
            assertNull(cache.advance(model, 0));
            assertSame(first, cache.advance(model, 1, true));
            assertEquals(List.of(chunk), cache.select(first, 1, BlockPos.ORIGIN, 0, 0, 0, 100));
            var all = complete(cache, model);
            assertSame(chunk, all.chunks().getFirst());
            assertEquals(all.chunks(), cache.select(all, 1, BlockPos.ORIGIN, 0, 0, 0, 100));
            cache.invalidate();
            assertFalse(cache.valid(first));
        }
    }

    @Test
    void translucentSelectedChunksSortFarToNearAndChunkRemainderResumes() {
        var input = model(new BlockPos(0, 0, 0), new BlockPos(1, 0, 0), new BlockPos(32, 0, 0), new BlockPos(96, 0, 0));
        try (var cache = new PreviewBlockModelCache(_ -> true, RecordingBaker::new, 8)) {
            var ready = complete(cache, input);
            var first = cache.select(ready, 1, BlockPos.ORIGIN, 0, 0, 0, 1000);
            assertEquals(List.of(0), first.stream().map(chunk -> chunk.key.x()).toList());
            var second = cache.select(ready, 1, BlockPos.ORIGIN, 0, 0, 0, 1000);
            assertEquals(List.of(0, 2), second.stream().map(chunk -> chunk.key.x()).toList());
            var all = cache.select(ready, 3, BlockPos.ORIGIN, 0, 0, 0, 1000);
            assertEquals(List.of(6, 2, 0), PreviewBlockModelCache.translucentOrder(all, BlockPos.ORIGIN, 0, 0, 0, ready.translucent)
                .stream().map(chunk -> chunk.key.x()).toList());
        }
    }

    @Test
    void catalogReplacementDuringAppendCannotUploadAndReleasesBuilderOnce() {
        var input = model(BlockPos.ORIGIN);
        var active = new AtomicReference<>(input);
        var baker = new RecordingBaker();
        try (var cache = new PreviewBlockModelCache(model -> model == active.get(), () -> baker, 8)) {
            baker.appendCallback = () -> {
                active.set(model(new BlockPos(1, 0, 0)));
                cache.invalidate();
            };
            assertNull(cache.advance(input, 100));
            assertTrue(baker.uploads.isEmpty());
            assertEquals(1, baker.closes);
            assertNull(cache.advance(input, 100));
            assertEquals(1, baker.closes);
        }
    }

    @Test
    void resourceEpochReplacementRejectsLateUploadAndClosesReturnedHandleExactlyOnce() {
        var input = model(BlockPos.ORIGIN);
        var baker = new RecordingBaker();
        try (var cache = new PreviewBlockModelCache(_ -> true, () -> baker, 8)) {
            baker.uploadCallback = cache::invalidate;
            assertNull(cache.advance(input, 100));
            assertEquals(List.of(0), baker.uploads);
            assertEquals(1, baker.closes);
            assertEquals(1, baker.meshes.getFirst().closes);
        }
        assertEquals(1, baker.closes);
        assertEquals(1, baker.meshes.getFirst().closes);
    }

    @Test
    void externalCloseDuringUploadRevokesRightsBeforeDrainingAndRejectsItsLateResult() {
        var input = model(BlockPos.ORIGIN);
        var baker = new RecordingBaker();
        var cache = new PreviewBlockModelCache(_ -> true, () -> baker, 8);
        baker.uploadCallback = cache::close;
        assertNull(cache.advance(input, 100));
        assertNull(cache.advance(input, 100));
        cache.close();
        assertEquals(List.of(0), baker.uploads);
        assertEquals(1, baker.closes);
        assertEquals(1, baker.meshes.getFirst().closes);
    }

    @Test
    void uploadFailureDrainsPreviouslyUploadedLayersAndNeverPublishesPartialCache() {
        var input = model(BlockPos.ORIGIN);
        var baker = new RecordingBaker();
        baker.failUpload = 2;
        try (var cache = new PreviewBlockModelCache(_ -> true, () -> baker, 8)) {
            assertThrows(IllegalStateException.class, () -> cache.advance(input, 100));
            assertEquals(List.of(0, 1, 2), baker.uploads);
            assertEquals(1, baker.closes);
            for (var mesh : baker.meshes) assertEquals(1, mesh.closes);
        }
        assertEquals(1, baker.closes);
    }

    @Test
    void lruReplacementAndRepeatedCloseReleaseEachLayerOnceEvenIfOneDeleteFails() {
        var bakers = new ObjectArrayList<RecordingBaker>();
        var cache = new PreviewBlockModelCache(_ -> true, () -> {
            var baker = new RecordingBaker();
            bakers.add(baker);
            return baker;
        }, 1);
        complete(cache, model(BlockPos.ORIGIN));
        complete(cache, model(new BlockPos(16, 0, 0)));
        for (var mesh : bakers.getFirst().meshes) assertEquals(1, mesh.closes);
        var failure = new IllegalStateException("failed delete");
        bakers.getLast().meshes.getFirst().closeFailure = failure;
        assertSame(failure, assertThrows(IllegalStateException.class, cache::close));
        cache.close();
        for (var baker : bakers) for (var mesh : baker.meshes) assertEquals(1, mesh.closes);
    }

    @Test
    void vmErrorDuringCleanupKeepsItsIdentityAndOtherLayerCleanupStillRuns() {
        var input = model(BlockPos.ORIGIN);
        var baker = new RecordingBaker();
        baker.failUpload = 2;
        var vmError = new OutOfMemoryError("synthetic ownership failure");
        baker.closeError = vmError;
        try (var cache = new PreviewBlockModelCache(_ -> true, () -> baker, 8)) {
            assertSame(vmError, assertThrows(OutOfMemoryError.class, () -> cache.advance(input, 100)));
            assertEquals(1, vmError.getSuppressed().length);
            assertEquals(1, baker.closes);
            for (var mesh : baker.meshes) assertEquals(1, mesh.closes);
        }
    }

    @Test
    void cachedCellRangesRetainWholeFacesAcrossFramesAndOnlyRemoveMatchedCells() {
        var ranges = new PreviewBlockModels.CellRanges();
        ranges.append(3, 4);
        ranges.append(3, 8);
        ranges.append(0, 12);
        ranges.append(7, 24);
        var draws = new java.util.ArrayList<Integer>();
        PreviewBlockModels.RangeSink sink = (first, count) -> {
            draws.add(first);
            draws.add(count);
        };
        for (int frame = 0; frame < 3; frame++) {
            ranges.emit(index -> index != 0, 40, sink);
            assertEquals(List.of(40, 8, 52, 12), draws);
            draws.clear();
        }
        ranges.emit(_ -> true, 40, sink);
        assertEquals(List.of(40, 24), draws);
        draws.clear();
        ranges.emit(_ -> false, 40, sink);
        assertTrue(draws.isEmpty());
    }

    @Test
    void displayAndPlaneFiltersKeepPreviouslyVisibleCells() {
        var input = model(new BlockPos(1, 0, 0), new BlockPos(2, 0, 0), new BlockPos(3, 1, 0), new BlockPos(4, 1, 0), new BlockPos(5, 1, 0));
        var catalog = new ClientStructureCatalog();
        var connection = new Object();
        catalog.connected(connection);
        var generation = input.generation();
        catalog.install(generation);
        var options = new StructureProjectionOptions(StructureProjectionOptions.Style.BLOCK_MODEL, true, new StructurePreviewModel.Layer(1), 100, 100, 2, 64);
        try (var previews = new StructurePreviews(catalog)) {
            assertTrue(previews.project(ID, input.settings(), BlockPos.ORIGIN, options));
            var state = new StructureProjectionState(previews);
            var world = new Object();
            state.tick(world, (_, cell, _) -> cell.position().getX() == 4 ? StructureProjectionState.Status.DISPLAY_MATCH : StructureProjectionState.Status.DIFFERENT);
            assertTrue(state.frame(world).isEmpty()); // two filtered cells still exhaust visits
            assertEquals(List.of(new BlockPos(3, 1, 0)), state.frame(world).stream().map(StructureProjectionState.Sample::position).toList());
            assertEquals(List.of(new BlockPos(3, 1, 0), new BlockPos(5, 1, 0)), state.frame(world).stream().map(StructureProjectionState.Sample::position).toList());
        }
    }

    @Test
    void blockVertexTintAlphaAndFullbrightPreservePositionAtlasUvAndSourceDataInBothByteOrders() {
        for (var order : List.of(ByteOrder.LITTLE_ENDIAN, ByteOrder.BIG_ENDIAN)) {
            int[] source = new int[28];
            for (int vertex = 0; vertex < 4; vertex++) {
                source[vertex * 7] = Float.floatToRawIntBits(vertex + 0.25f);
                source[vertex * 7 + 1] = Float.floatToRawIntBits(0.5f);
                source[vertex * 7 + 2] = Float.floatToRawIntBits(1);
                source[vertex * 7 + 3] = order == ByteOrder.LITTLE_ENDIAN ? 0x80C86432 : 0x3264C880;
                source[vertex * 7 + 4] = 0x3F123456;
                source[vertex * 7 + 5] = 0x3EABCDEF;
                source[vertex * 7 + 6] = 0x00040020;
            }
            var buffer = new BufferBuilder(128);
            buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.BLOCK);
            buffer.getByteBuffer().order(order);
            PreviewBlockVertices.append(buffer, source, 0, 0x804020, order, BlockPos.ORIGIN);
            PreviewBlockVertices.append(buffer, source, 0, 0x804020, order, new BlockPos(3, 4, 5));
            var cached = new IntArrayList();
            PreviewBlockVertices.append(cached, source, 0, 0x804020, order, BlockPos.ORIGIN);
            PreviewBlockVertices.append(cached, source, 0, -1, order, null);
            PreviewBlockVertices.append(buffer, cached.elements(), 28, 28);
            buffer.finishDrawing();
            var prepared = buffer.getByteBuffer().asIntBuffer();
            assertEquals(12, buffer.getVertexCount());
            for (int index = 0; index < 28; index++) {
                assertEquals(prepared.get(index), cached.getInt(index));
                assertEquals(source[index], prepared.get(56 + index));
            }
            for (int vertex = 0; vertex < 4; vertex++) {
                assertEquals(order == ByteOrder.LITTLE_ENDIAN ? 0x53191919 : 0x19191953, prepared.get(vertex * 7 + 3));
                assertEquals(0x00F000F0, prepared.get(vertex * 7 + 6));
                for (int offset : new int[]{0, 1, 2, 4, 5})
                    assertEquals(source[vertex * 7 + offset], prepared.get(vertex * 7 + offset));
                assertEquals(vertex + 3.25f, Float.intBitsToFloat(prepared.get(28 + vertex * 7)));
                assertEquals(4.5f, Float.intBitsToFloat(prepared.get(28 + vertex * 7 + 1)));
                assertEquals(6f, Float.intBitsToFloat(prepared.get(28 + vertex * 7 + 2)));
                assertEquals(0x00040020, source[vertex * 7 + 6]);
            }
        }
    }

    @Test
    void addonCloseRevokesServiceBeforeCallbacksAndDrainsOtherCallbacksAfterFailure() {
        var previews = new StructurePreviews(new ClientStructureCatalog());
        var calls = new ObjectArrayList<String>();
        previews.onClosed(() -> {
            assertTrue(previews.closed());
            calls.add("first");
        });
        var failure = new IllegalStateException("synthetic close callback");
        previews.onClosed(() -> {
            calls.add("second");
            previews.close();
            assertThrows(IllegalStateException.class, () -> previews.onClosed(() -> {
            }));
            throw failure;
        });
        assertSame(failure, assertThrows(IllegalStateException.class, previews::close));
        previews.close();
        assertEquals(List.of("second", "first"), calls);
    }

    @Test
    void filteredSampleCpuPreparationAndQuadEmissionBothResumeAndDoNotRenderOldFilteredCells() {
        var input = model(BlockPos.ORIGIN);
        var sample = new StructureProjectionState.Sample(input.cells().getFirst(), BlockPos.ORIGIN, StructureProjectionState.Status.UNKNOWN);
        var prepared = new int[1];
        var cpu = new PreviewSampleBlockModels((_, _) -> sink -> {
            sink.put(0, sampleQuad(++prepared[0]), 0, -1, null);
            return prepared[0] == 3;
        });
        var emitted = new IntArrayList();
        assertEquals(List.of(sample), cpu.present(input, List.of(sample), 1, () -> true, (data, offset, _) -> emitted.add(data[offset])));
        assertEquals(0, prepared[0]); // only admission was permitted
        assertEquals(List.of(sample), cpu.present(input, List.of(sample), 2, () -> true, (data, offset, _) -> emitted.add(data[offset])));
        assertEquals(2, prepared[0]);
        assertTrue(emitted.isEmpty());
        assertTrue(cpu.present(input, List.of(sample), 2, () -> true, (data, offset, _) -> emitted.add(data[offset])).isEmpty());
        assertEquals(List.of(1), emitted);
        cpu.present(input, List.of(sample), 1, () -> true, (data, offset, _) -> emitted.add(data[offset]));
        cpu.present(input, List.of(), 100, () -> true, (data, offset, _) -> emitted.add(data[offset])); // C has hidden it this frame
        assertEquals(List.of(1, 2), emitted);
        cpu.present(input, List.of(sample), 1, () -> true, (data, offset, _) -> emitted.add(data[offset]));
        assertEquals(List.of(1, 2, 3), emitted);
        assertEquals(3, prepared[0]);
    }

    @Test
    void circularQuadRangesWrapWithoutDrawingHiddenOrPreviouslySelectedCells() {
        var input = model(BlockPos.ORIGIN, new BlockPos(16, 0, 0));
        var first = new StructureProjectionState.Sample(input.cells().getFirst(), BlockPos.ORIGIN, StructureProjectionState.Status.UNKNOWN);
        var second = new StructureProjectionState.Sample(input.cells().getLast(), new BlockPos(16, 0, 0), StructureProjectionState.Status.UNKNOWN);
        var cpu = new PreviewSampleBlockModels((_, cell) -> sink -> {
            for (int i = 0; i < 3; i++) sink.put(0, sampleQuad(cell.position().getX() + i), 0, -1, null);
            return true;
        });
        var emitted = new IntArrayList();
        PreviewSampleBlockModels.VertexSink collect = (data, start, length) -> {
            for (int i = start; i < start + length; i += 28) emitted.add(data[i]);
        };
        cpu.present(input, List.of(first, second), 10, () -> true, collect);
        assertEquals(List.of(0, 1, 2, 16, 17, 18), emitted);
        emitted.clear();
        cpu.present(input, List.of(second), 2, () -> true, collect);
        assertEquals(List.of(16, 17), emitted);
        emitted.clear();
        cpu.present(input, List.of(second, first), 3, () -> true, collect);
        assertEquals(List.of(18, 16, 17), emitted);
    }

    @Test
    void batchedWireBoxesHaveIndependentEdgesAndColors() {
        var buffer = new BufferBuilder(512);
        buffer.begin(GL11.GL_LINES, DefaultVertexFormats.POSITION_COLOR);
        PreviewBlockVertices.outline(buffer, -4, 3, 5, 0, 1, 0, 0, 1);
        PreviewBlockVertices.outline(buffer, 11, 3, 5, 0, 0, 1, 0, 1);
        buffer.finishDrawing();
        var vertices = buffer.getByteBuffer();
        int stride = DefaultVertexFormats.POSITION_COLOR.getSize();
        var edges = new ObjectOpenHashSet<Set<BlockPos>>();
        for (int vertex = 0; vertex < buffer.getVertexCount(); vertex += 2) {
            int offset = stride * vertex;
            var start = new BlockPos(vertices.getFloat(offset), vertices.getFloat(offset + 4), vertices.getFloat(offset + 8));
            int end = offset + stride;
            var finish = new BlockPos(vertices.getFloat(end), vertices.getFloat(end + 4), vertices.getFloat(end + 8));
            assertEquals(1.0, start.distanceSq(finish));
            assertEquals(vertices.getInt(offset + 12), vertices.getInt(end + 12));
            assertEquals(255, Byte.toUnsignedInt(vertices.get(offset + (start.getX() < 0 ? 12 : 13))));
            assertTrue(edges.add(Set.of(start, finish)));
        }
        assertEquals(24, edges.size());
    }

    @Test
    void resourceReplacementDuringSamplePreparationCannotPublishOrEmitLateCpuQuads() {
        var input = model(BlockPos.ORIGIN);
        var sample = new StructureProjectionState.Sample(input.cells().getFirst(), BlockPos.ORIGIN, StructureProjectionState.Status.UNKNOWN);
        var reference = new PreviewSampleBlockModels[1];
        reference[0] = new PreviewSampleBlockModels((_, _) -> sink -> {
            reference[0].invalidate();
            sink.put(0, sampleQuad(1), 0, -1, null);
            return true;
        });
        var emitted = new ObjectArrayList<int[]>();
        assertTrue(reference[0].present(input, List.of(sample), 100, () -> true, (data, _, _) -> emitted.add(data)).isEmpty());
        assertTrue(emitted.isEmpty());
    }

    @Test
    void lowBudgetPendingPreparationSurvivesChangingSampleRoundsUntilNativeQuadsAreReady() {
        var input = model(BlockPos.ORIGIN, new BlockPos(16, 0, 0));
        var first = new StructureProjectionState.Sample(input.cells().getFirst(), BlockPos.ORIGIN, StructureProjectionState.Status.UNKNOWN);
        var second = new StructureProjectionState.Sample(input.cells().getLast(), new BlockPos(16, 0, 0), StructureProjectionState.Status.UNKNOWN);
        var admitted = new int[1];
        var cpu = new PreviewSampleBlockModels((_, cell) -> {
            admitted[0]++;
            var step = new int[1];
            return sink -> {
                sink.put(0, sampleQuad(cell.position().getX() * 10 + ++step[0]), 0, -1, null);
                return step[0] == 2;
            };
        });
        var emitted = new IntArrayList();
        for (int round = 0; round < 3; round++) {
            cpu.present(input, List.of(first), 1, () -> true, (data, offset, _) -> emitted.add(data[offset]));
            cpu.present(input, List.of(second), 1, () -> true, (data, offset, _) -> emitted.add(data[offset]));
            cpu.present(input, List.of(), 1, () -> true, (data, offset, _) -> emitted.add(data[offset]));
        }
        assertTrue(emitted.isEmpty());
        assertEquals(2, admitted[0]);
        cpu.present(input, List.of(first), 1, () -> true, (data, offset, _) -> emitted.add(data[offset]));
        cpu.present(input, List.of(second), 1, () -> true, (data, offset, _) -> emitted.add(data[offset]));
        assertEquals(List.of(1, 161), emitted);
        assertEquals(2, admitted[0]);
    }

    @Test
    void stableVisibleSampleListDoesNotStarveLaterCellsAtSingleVisitBudget() {
        var input = model(BlockPos.ORIGIN, new BlockPos(16, 0, 0));
        var first = new StructureProjectionState.Sample(input.cells().getFirst(), BlockPos.ORIGIN, StructureProjectionState.Status.UNKNOWN);
        var second = new StructureProjectionState.Sample(input.cells().getLast(), new BlockPos(16, 0, 0), StructureProjectionState.Status.UNKNOWN);
        var cpu = new PreviewSampleBlockModels((_, cell) -> sink -> {
            sink.put(0, sampleQuad(cell.position().getX()), 0, -1, null);
            return true;
        });
        var emitted = new IntArrayList();
        for (int frame = 0; frame < 8; frame++)
            cpu.present(input, List.of(second, first), 1, () -> true, (data, offset, _) -> emitted.add(data[offset]));
        assertTrue(emitted.contains(0));
        assertTrue(emitted.contains(16));
    }

    @Test
    void fairSampleWorkStillEmitsChosenQuadsInCallerFarToNearOrder() {
        var input = model(BlockPos.ORIGIN, new BlockPos(16, 0, 0));
        var first = new StructureProjectionState.Sample(input.cells().getFirst(), BlockPos.ORIGIN, StructureProjectionState.Status.UNKNOWN);
        var second = new StructureProjectionState.Sample(input.cells().getLast(), new BlockPos(16, 0, 0), StructureProjectionState.Status.UNKNOWN);
        var cpu = new PreviewSampleBlockModels((_, cell) -> sink -> {
            sink.put(0, sampleQuad(cell.position().getX()), 0, -1, null);
            return true;
        });
        var emitted = new IntArrayList();
        for (int frame = 0; frame < 6; frame++)
            cpu.present(input, List.of(second, first), 1, () -> true, (_, _, _) -> {
            });
        cpu.present(input, List.of(second, first), 2, () -> true, (data, offset, _) -> emitted.add(data[offset]));
        assertEquals(List.of(16, 0), emitted);
    }

    private static final class Mesh implements PreviewBlockModelCache.LayerMesh {
        int closes;
        RuntimeException closeFailure;

        @Override
        public void close() {
            closes++;
            if (closeFailure != null) throw closeFailure;
        }
    }

    private static final class RecordingBaker implements PreviewBlockModelCache.ChunkBaker {
        final ObjectArrayList<StructurePreviewModel.Cell> cells = new ObjectArrayList<>();
        final IntArrayList uploads = new IntArrayList();
        final ObjectArrayList<Mesh> meshes = new ObjectArrayList<>();
        int closes;
        boolean empty;
        Runnable appendCallback, uploadCallback;
        int failUpload = -1;
        int appendRemainder;
        Error closeError;

        @Override
        public boolean appendStep(int index, StructurePreviewModel.Cell cell) {
            cells.add(cell);
            if (appendCallback != null) appendCallback.run();
            return appendRemainder-- <= 0;
        }

        @Override
        public PreviewBlockModelCache.LayerMesh upload(int layer) {
            uploads.add(layer);
            if (layer == failUpload) throw new IllegalStateException("failed upload");
            if (uploadCallback != null) uploadCallback.run();
            if (empty) return null;
            var mesh = new Mesh();
            meshes.add(mesh);
            return mesh;
        }

        @Override
        public void close() {
            closes++;
            if (closeError != null) throw closeError;
        }
    }
}
