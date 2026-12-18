package com.circulation.prototype_eng.client.render;

import com.circulation.prototype_eng.api.client.render.MachineRenderPass;
import com.circulation.prototype_eng.client.render.gecko.GeckoModelBaker;
import com.circulation.prototype_eng.client.render.gecko.GeckoRenderRequest;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.math.BlockPos;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.lwjgl.opengl.GL11;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static com.circulation.prototype_eng.client.render.BModelFixtures.CpuUploader;
import static com.circulation.prototype_eng.client.render.BModelFixtures.request;
import static com.circulation.prototype_eng.client.render.BModelFixtures.resources;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModelBufferOwnershipTest {
    @TempDir
    Path root;

    @Test
    void retirementWaitsForReadersAndAnExistingReaderCanHandoffToALaterPhase() {
        var releases = new AtomicInteger();
        var client = new ModelClientThread(Thread.currentThread(), Runnable::run);
        var result = new BuiltModelBuffers(BlockPos.ORIGIN, Map.of(), Map.of(), Map.of(),
            new ModelBufferPool(), new DirectVertexBufferPool(), client, releases::incrementAndGet);
        var lease = Objects.requireNonNull(result.borrow());
        result.retire();
        assertNull(result.borrow());
        var deferred = lease.fork();
        lease.close();
        lease.close();
        assertEquals(0, releases.get());
        assertSame(result, deferred.buffers());
        deferred.close();
        assertEquals(1, releases.get());
        assertThrows(IllegalStateException.class, deferred::fork);
        result.retire();
        assertEquals(1, releases.get());
    }

    @Test
    void oldMappedWriterIsNotUnmappedOrDeletedUntilItExitsAndCannotPublishIntoANewEntry() throws Exception {
        var client = new ModelClientThread(Thread.currentThread(), Runnable::run);
        var gpu = new CpuUploader(client);
        try (var assets = new ModelAssets(client, resources("{\"animations\":{}}"), root)) {
            var request = request(assets, new GeckoRenderRequest.Owner(), GeckoModelBaker.BakeMode.ANIMATED_ONLY, List.of(), 0);
            var old = Objects.requireNonNull(gpu.tryMap(request, MachineRenderPass.DEFAULT, 112));
            old.writerView().put(new int[28]);
            gpu.retire(request.baseKey());
            assertEquals(0, gpu.deletes.get(1));
            assertEquals(0, gpu.unmaps.get(1));
            var newer = Objects.requireNonNull(gpu.tryMap(request, MachineRenderPass.DEFAULT, 112));
            assertNull(gpu.finish(old, 112, true));
            assertEquals(1, gpu.unmaps.get(1));
            assertEquals(1, gpu.deletes.get(1));
            var draw = Objects.requireNonNull(gpu.finish(newer, 112, true));
            draw.draw();
            assertEquals(List.of(4), gpu.draws);
            draw.close();
            gpu.retire(request.owner());
            gpu.close();
            assertTrue(gpu.deletes.values().intStream().allMatch(count -> count == 1));
        }
    }

    @Test
    void twoDrawnSlotsForcePackedFallbackAndOnlyAnExitedReaderMakesASlotReusable() throws Exception {
        var client = new ModelClientThread(Thread.currentThread(), Runnable::run);
        var gpu = new CpuUploader(client);
        try (var assets = new ModelAssets(client, resources("{\"animations\":{}}"), root)) {
            var request = request(assets, new GeckoRenderRequest.Owner(), GeckoModelBaker.BakeMode.ANIMATED_ONLY, List.of(), 0);
            var one = Objects.requireNonNull(gpu.finish(Objects.requireNonNull(gpu.tryMap(request, MachineRenderPass.DEFAULT, 112)), 112, true));
            var two = Objects.requireNonNull(gpu.finish(Objects.requireNonNull(gpu.tryMap(request, MachineRenderPass.DEFAULT, 112)), 112, true));
            assertNull(gpu.tryMap(request, MachineRenderPass.DEFAULT, 112));
            one.close();
            var next = Objects.requireNonNull(gpu.tryMap(request, MachineRenderPass.DEFAULT, 112));
            assertNull(gpu.finish(next, 0, false));
            two.close();
            gpu.close();
            assertEquals(2, gpu.next);
            assertEquals(1, gpu.deletes.get(1));
            assertEquals(1, gpu.deletes.get(2));
        }
    }

    @Test
    void positiveUnmapFailureRejectsTheOutputAndClosesTheOriginalSlotExactlyOnce() throws Exception {
        var client = new ModelClientThread(Thread.currentThread(), Runnable::run);
        var gpu = new CpuUploader(client);
        gpu.failUnmapId = 1;
        try (var assets = new ModelAssets(client, resources("{\"animations\":{}}"), root)) {
            var request = request(assets, new GeckoRenderRequest.Owner(), GeckoModelBaker.BakeMode.ANIMATED_ONLY, List.of(), 0);
            var ticket = Objects.requireNonNull(gpu.tryMap(request, MachineRenderPass.DEFAULT, 112));
            assertThrows(IllegalStateException.class, () -> gpu.finish(ticket, 112, true));
            assertEquals(1, gpu.unmaps.get(1));
            assertEquals(1, gpu.deletes.get(1));
            assertThrows(IllegalStateException.class, () -> gpu.finish(ticket, 0, false));
            gpu.close();
        }
    }

    @Test
    void thrownUnmapErrorRemainsTheOriginalFailureAndAggregatesEveryNativeDeleteFailure() throws Exception {
        var client = new ModelClientThread(Thread.currentThread(), Runnable::run);
        var original = new AssertionError("native unmap error");
        var cleanup = new IllegalStateException("native delete failure");
        var gpu = new CpuUploader(client) {
            @Override
            protected boolean unmapBuffer(int id) {
                super.unmapBuffer(id);
                throw original;
            }

            @Override
            protected void deleteBuffer(int id) {
                super.deleteBuffer(id);
                throw cleanup;
            }
        };
        try (var assets = new ModelAssets(client, resources("{\"animations\":{}}"), root)) {
            var request = request(assets, new GeckoRenderRequest.Owner(), GeckoModelBaker.BakeMode.ANIMATED_ONLY, List.of(), 0);
            var ticket = Objects.requireNonNull(gpu.tryMap(request, MachineRenderPass.DEFAULT, 112));
            assertSame(original, assertThrows(AssertionError.class, () -> gpu.finish(ticket, 112, true)));
            assertArrayEquals(new Throwable[]{cleanup}, original.getSuppressed());
            assertTrue(ticket.finished());
            assertEquals(1, gpu.deletes.get(1));
            gpu.close();
            assertEquals(1, gpu.deletes.get(1));
        }
    }

    @Test
    void lastReaderCleanupAttemptsEveryResourceAndPreservesTheFirstError() {
        var client = new ModelClientThread(Thread.currentThread(), Runnable::run);
        var visits = new AtomicInteger();
        var original = new AssertionError("builder release");
        var packedFailure = new IllegalStateException("packed release");
        var extraFailure = new IllegalArgumentException("texture release");
        var builders = new ModelBufferPool() {
            @Override
            public synchronized void release(BufferBuilder buffer) {
                visits.incrementAndGet();
                throw original;
            }
        };
        var direct = new DirectVertexBufferPool() {
            @Override
            public synchronized void release(ByteBuffer bytes) {
                visits.incrementAndGet();
                throw packedFailure;
            }
        };
        var result = new BuiltModelBuffers(BlockPos.ORIGIN,
            Map.of(MachineRenderPass.DEFAULT, builders.borrow(32)), Map.of(MachineRenderPass.DEFAULT, ByteBuffer.allocateDirect(28)), Map.of(),
            builders, direct, client, () -> {
            visits.incrementAndGet();
            throw extraFailure;
        });
        var reader = Objects.requireNonNull(result.borrow());
        result.retire();
        assertSame(original, assertThrows(AssertionError.class, reader::close));
        assertEquals(3, visits.get());
        assertArrayEquals(new Throwable[]{packedFailure, extraFailure}, original.getSuppressed());
        reader.close();
        result.retire();
        assertEquals(3, visits.get());
    }

    @Test
    void queuedGpuCleanupSurvivesARejectedWakeupAndRunsOnTheCapturedOwner() throws Exception {
        var client = new ModelClientThread(Thread.currentThread(), ignored -> {
            throw new RejectedExecutionException("fixture rejection");
        });
        var gpu = new CpuUploader(client);
        try (var assets = new ModelAssets(client, resources("{\"animations\":{}}"), root)) {
            var request = request(assets, new GeckoRenderRequest.Owner(), GeckoModelBaker.BakeMode.ANIMATED_ONLY, List.of(), 0);
            var draw = Objects.requireNonNull(gpu.finish(Objects.requireNonNull(gpu.tryMap(request, MachineRenderPass.DEFAULT, 112)), 112, true));
            gpu.retire(request.owner());
            var failure = new AtomicReference<Throwable>();
            var worker = Thread.ofPlatform().start(() -> {
                try {
                    draw.close();
                } catch (RuntimeException exception) {
                    failure.set(exception);
                }
            });
            worker.join(5000);
            assertFalse(worker.isAlive());
            assertInstanceOf(RejectedExecutionException.class, failure.get());
            assertEquals(0, gpu.deletes.get(1));
            client.drain();
            assertEquals(1, gpu.deletes.get(1));
            client.drain();
            gpu.close();
        }
    }

    @Test
    void bufferBudgetsKeepUsefulSmallerEntriesAndOversizeBorrowDoesNotPinEverything() {
        var pool = new ModelBufferPool(new ModelBufferPool.Limits(32 * 1024, 128 * 1024, 1, 96 * 1024, 0, 128 * 1024, 0));
        var small = pool.borrow(32 * 1024);
        var large = pool.borrow(64 * 1024);
        var newer = pool.borrow(96 * 1024);
        pool.release(small);
        pool.release(large);
        pool.release(newer);
        assertSame(small, pool.borrow(32 * 1024));
        assertSame(newer, pool.borrow(96 * 1024));
        pool.close();
        pool.release(large);
        assertNotSame(large, pool.borrow(64 * 1024));
        var direct = new DirectVertexBufferPool(64 * 1024);
        var first = direct.borrow(32 * 1024);
        var big = direct.borrow(64 * 1024);
        direct.release(first);
        direct.release(big);
        assertSame(first, direct.borrow(32 * 1024));
        direct.close();
    }

    @Test
    void retainedBatchReusesUploadsAndRebuildsWhenTransparentOrderChanges() {
        var client = new ModelClientThread(Thread.currentThread(), Runnable::run);
        var pass = MachineRenderPass.TRANSPARENT;
        var gpu = new CpuUploader(client);
        try (gpu; var direct = new DirectVertexBufferPool(); var builders = new ModelBufferPool()) {
            var leases = new ArrayList<BuiltModelBuffers.Lease>();
            try {
                for (int i = 1; i <= 3; i++) {
                    var buffer = builders.borrow(112);
                    buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR_NORMAL);
                    var data = new int[28];
                    data[0] = i;
                    buffer.addVertexData(data);
                    buffer.finishDrawing();
                    var result = new BuiltModelBuffers(BlockPos.ORIGIN, Map.of(pass, buffer), Map.of(), Map.of(),
                        builders, direct, client, () -> {});
                    leases.add(Objects.requireNonNull(result.borrow()));
                    result.retire();
                }
                gpu.drawMultiple(leases, pass);
                gpu.drawMultiple(leases, pass);
                assertEquals(1, gpu.uploads.size());
                Collections.swap(leases, 1, 2);
                gpu.drawMultiple(leases, pass);
                assertEquals(2, gpu.uploads.size());
                assertEquals(List.of(12, 12, 12), gpu.draws);
                var bytes = ByteBuffer.wrap(gpu.uploads.getLast()).order(ByteOrder.nativeOrder());
                assertEquals(3, bytes.getInt(4 * ReusableModelVboUploader.STRIDE));
                assertEquals(2, bytes.getInt(8 * ReusableModelVboUploader.STRIDE));
            } finally {
                leases.forEach(BuiltModelBuffers.Lease::close);
            }
        }
        assertEquals(1, gpu.deletes.get(1));
    }

    @Test
    void mergingLargeGeometryKeepsWholeQuadsInOrderWithoutConsumingTheSource() {
        var client = new ModelClientThread(Thread.currentThread(), Runnable::run);
        int side = 128;
        int rowVertices = side * 6 * 4;
        int stride = ReusableModelVboUploader.STRIDE;
        try (var gpu = new CpuUploader(client) {
            int vertex;

            @Override
            protected void drawClient(ByteBuffer bytes, int vertices) {
                super.drawClient(bytes, vertices);
                assertEquals(0, vertices % 4);
                assertEquals(vertices * stride, bytes.remaining());
                for (int index = 0; index < vertices; index++)
                    assertEquals(vertex++ % rowVertices, bytes.getInt(index * stride));
            }
        }; var direct = new DirectVertexBufferPool(); var builders = new ModelBufferPool()) {
            gpu.vbo = false;
            int offset = Integer.BYTES;
            var row = direct.borrow(offset + rowVertices * stride);
            row.limit(offset + rowVertices * stride);
            row.position(offset);
            for (int index = 0; index < rowVertices; index++) row.putInt(offset + index * stride, index);
            var result = new BuiltModelBuffers(BlockPos.ORIGIN, Map.of(), Map.of(MachineRenderPass.DEFAULT, row), Map.of(),
                builders, direct, client, () -> {});
            try (var lease = Objects.requireNonNull(result.borrow())) {
                gpu.drawMultiple(Collections.nCopies(side, lease), MachineRenderPass.DEFAULT);
                assertEquals(offset, row.position());
                assertEquals(side * rowVertices, gpu.vertex);
            } finally {
                result.retire();
            }
        }
    }

    @Test
    void mixedCpuBatchesKeepDrawOrderAcrossResidentBuffersAndScratchResizing() throws Exception {
        var client = new ModelClientThread(Thread.currentThread(), Runnable::run);
        var pass = MachineRenderPass.DEFAULT;
        var releases = new AtomicInteger();
        int quad = 4 * ReusableModelVboUploader.STRIDE;
        try (var assets = new ModelAssets(client, resources("{\"animations\":{}}"), root);
             var gpu = new CpuUploader(client); var direct = new DirectVertexBufferPool(); var builders = new ModelBufferPool()) {
            gpu.vbo = false;
            var request = request(assets, new GeckoRenderRequest.Owner(), GeckoModelBaker.BakeMode.ANIMATED_ONLY, List.of(), 0);
            var ticket = Objects.requireNonNull(gpu.tryMap(request, pass, 2 * quad));
            var draw = Objects.requireNonNull(gpu.finish(ticket, 2 * quad, true));
            var resident = new BuiltModelBuffers(BlockPos.ORIGIN, Map.of(), Map.of(), Map.of(pass, draw),
                builders, direct, client, releases::incrementAndGet);
            var leases = new ArrayList<BuiltModelBuffers.Lease>();
            for (int quads = 1; quads <= 3; quads++) {
                int size = quads * quad;
                var bytes = direct.borrow(size);
                bytes.limit(size);
                var result = new BuiltModelBuffers(BlockPos.ORIGIN, Map.of(), Map.of(pass, bytes), Map.of(),
                    builders, direct, client, releases::incrementAndGet);
                leases.add(Objects.requireNonNull(result.borrow()));
                result.retire();
            }
            try (var mapped = Objects.requireNonNull(resident.borrow())) {
                var mixed = List.of(leases.getFirst(), mapped, leases.get(1), leases.getLast());
                gpu.drawMultiple(mixed, pass);
                gpu.drawMultiple(leases, pass);
                gpu.drawMultiple(mixed, pass);
                assertEquals(List.of(4, 8, 20, 24, 4, 8, 20), gpu.draws);
            } finally {
                resident.retire();
                leases.forEach(BuiltModelBuffers.Lease::close);
            }
            assertEquals(leases.size() + 1, releases.get());
        }
    }
}
