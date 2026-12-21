package com.circulation.prototype_eng.client.render;

import com.circulation.prototype_eng.api.client.render.MachineRenderPass;
import com.circulation.prototype_eng.client.render.gecko.GeckoGeoModelInstances;
import com.circulation.prototype_eng.client.render.gecko.GeckoModelBaker;
import com.circulation.prototype_eng.client.render.gecko.GeckoModelBuildTask;
import com.circulation.prototype_eng.client.render.gecko.GeckoRenderRequest;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static com.circulation.prototype_eng.client.render.BModelFixtures.ANIMATION;
import static com.circulation.prototype_eng.client.render.BModelFixtures.CpuUploader;
import static com.circulation.prototype_eng.client.render.BModelFixtures.GEO;
import static com.circulation.prototype_eng.client.render.BModelFixtures.TEXTURE;
import static com.circulation.prototype_eng.client.render.BModelFixtures.request;
import static com.circulation.prototype_eng.client.render.BModelFixtures.resources;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SuppressWarnings("TryFinallyCanBeTryWithResources") // These assertions exercise task/cache retirement before each reader and native resource exits.
class GeckoBuildOutputsTest {
    static final String ANIMATIONS = "{\"animations\":{\"move\":{\"loop\":true,\"animation_length\":2,\"bones\":{\"root\":{\"position\":[0,0,0]}}}}}";
    static final String TWO_PASSES = """
        {"format_version":"1.12.0","minecraft:geometry":[{"description":{"identifier":"geometry.test","texture_width":64,"texture_height":64},
        "bones":[{"name":"root","pivot":[0,0,0],"cubes":[{"origin":[0,0,0],"size":[16,16,16],"uv":[0,0]}]},
        {"name":"bloom_child","parent":"root","pivot":[0,0,0],"cubes":[{"origin":[0,16,0],"size":[16,16,16],"uv":[0,0]}]}]}]}
        """;
    @TempDir
    Path root;

    private static int[] ints(ByteBuffer bytes, int count) {
        int[] values = new int[count];
        bytes.duplicate().order(ByteOrder.nativeOrder()).asIntBuffer().get(values);
        return values;
    }

    private GeckoModelBuildTask task(GeckoRenderRequest request, ModelAssets assets, ModelBufferPool builders,
                                     DirectVertexBufferPool direct, ModelClientThread client, CpuUploader gpu, boolean mapped) {
        return new GeckoModelBuildTask(request, new GeckoGeoModelInstances.Instance(request, assets, new GeckoModelBaker()), assets, builders, direct, client, gpu, mapped);
    }

    @Test
    void mixedWholeCubeAndSingleFaceBatchesPreserveAllThreeOutputsByteCountsAndWorldBounds() throws Exception {
        var resources = resources(ANIMATIONS);
        resources.put(GEO, """
            {"format_version":"1.12.0","minecraft:geometry":[{"description":{"identifier":"geometry.mixed","texture_width":64,"texture_height":64},
            "bones":[{"name":"root","pivot":[0,0,0],"cubes":[
            {"origin":[0,0,0],"size":[16,16,16],"uv":[0,0]},
            {"origin":[16,0,0],"size":[16,0,16],"mirror":true,"uv":[0,0]},
            {"origin":[0,16,0],"size":[16,16,16],"uv":{"west":{"uv":[0,0],"uv_size":[16,16]}}}]}]}]}
            """);
        var client = new ModelClientThread(Thread.currentThread(), Runnable::run);
        var builders = new ModelBufferPool();
        var direct = new DirectVertexBufferPool();
        var gpu = new CapturingUploader(client);
        try (var assets = new ModelAssets(client, resources, root)) {
            assets.select(List.of(GEO, TEXTURE, ANIMATION));
            var all = request(assets, new GeckoRenderRequest.Owner(), GeckoModelBaker.BakeMode.ALL, List.of("move"), 0);
            var packed = request(assets, new GeckoRenderRequest.Owner(), GeckoModelBaker.BakeMode.ANIMATED_ONLY, List.of("move"), 0);
            var mapped = request(assets, new GeckoRenderRequest.Owner(), GeckoModelBaker.BakeMode.ANIMATED_ONLY, List.of("move"), 0);
            var ordinaryTask = task(all, assets, builders, direct, client, gpu, false);
            var packedTask = task(packed, assets, builders, direct, client, gpu, false);
            var mappedTask = task(mapped, assets, builders, direct, client, gpu, true);
            try {
                ordinaryTask.run();
                packedTask.run();
                mappedTask.run();
                assertNull(ordinaryTask.failure());
                assertNull(packedTask.failure());
                assertNull(mappedTask.failure());
                try (var ordinaryLease = Objects.requireNonNull(ordinaryTask.borrow());
                     var packedLease = Objects.requireNonNull(packedTask.borrow());
                     var mappedLease = Objects.requireNonNull(mappedTask.borrow())) {
                    var buffer = ordinaryLease.buffers().builders().get(MachineRenderPass.DEFAULT);
                    assertEquals(52, buffer.getVertexCount());
                    int intCount = 52 * 7;
                    var directBytes = packedLease.buffers().packed().get(MachineRenderPass.DEFAULT);
                    assertEquals(intCount * 4, directBytes.limit());
                    assertArrayEquals(ints(buffer.getByteBuffer(), intCount), ints(directBytes, intCount));
                    assertArrayEquals(ints(buffer.getByteBuffer(), intCount), ints(gpu.mapped.get(MachineRenderPass.DEFAULT), intCount));
                    for (var result : List.of(ordinaryLease.buffers(), packedLease.buffers(), mappedLease.buffers())) {
                        assertNull(result.bloomBounds());
                        var bounds = Objects.requireNonNull(result.bounds());
                        assertEquals(-1.5, bounds.minX, 1e-6);
                        assertEquals(.5, bounds.maxX, 1e-6);
                        assertEquals(.01, bounds.minY, 1e-6);
                        assertEquals(2.01, bounds.maxY, 1e-6);
                        assertEquals(.5, bounds.minZ, 1e-6);
                        assertEquals(1.5, bounds.maxZ, 1e-6);
                    }
                }
            } finally {
                ordinaryTask.retire();
                packedTask.retire();
                mappedTask.retire();
                gpu.retire(mapped.owner());
            }
        } finally {
            gpu.close();
            builders.close();
            direct.close();
        }
    }

    @Test
    void loadedGeckoGeometryReachesOrdinaryPackedAndNativeWriterOutputsWithTheSameRoutedVertices() throws Exception {
        var client = new ModelClientThread(Thread.currentThread(), Runnable::run);
        var resources = resources(ANIMATIONS);
        resources.put(GEO, TWO_PASSES);
        var builders = new ModelBufferPool();
        var direct = new DirectVertexBufferPool();
        var gpu = new CapturingUploader(client);
        try (var assets = new ModelAssets(client, resources, root)) {
            assets.select(List.of(GEO, TEXTURE, ANIMATION));
            var all = request(assets, new GeckoRenderRequest.Owner(), GeckoModelBaker.BakeMode.ALL, List.of("move"), 0);
            var packed = request(assets, new GeckoRenderRequest.Owner(), GeckoModelBaker.BakeMode.ANIMATED_ONLY, List.of("move"), 0);
            var mapped = request(assets, new GeckoRenderRequest.Owner(), GeckoModelBaker.BakeMode.ANIMATED_ONLY, List.of("move"), 0);
            var ordinaryTask = task(all, assets, builders, direct, client, gpu, false);
            ordinaryTask.run();
            var packedTask = task(packed, assets, builders, direct, client, gpu, false);
            packedTask.run();
            var mappedTask = task(mapped, assets, builders, direct, client, gpu, true);
            mappedTask.run();
            assertNull(ordinaryTask.failure());
            assertNull(packedTask.failure());
            assertNull(mappedTask.failure());
            var ordinaryLease = Objects.requireNonNull(ordinaryTask.borrow());
            var packedLease = Objects.requireNonNull(packedTask.borrow());
            var mappedLease = Objects.requireNonNull(mappedTask.borrow());
            try {
                assertEquals(Set.of(MachineRenderPass.DEFAULT, MachineRenderPass.BLOOM), ordinaryLease.buffers().builders().keySet());
                for (var result : List.of(ordinaryLease.buffers(), packedLease.buffers(), mappedLease.buffers())) {
                    var complete = Objects.requireNonNull(result.bounds());
                    var glow = Objects.requireNonNull(result.bloomBounds());
                    assertEquals(complete.union(glow), complete);
                    assertTrue(glow.minY > complete.minY);
                    assertEquals(complete.maxY, glow.maxY);
                    assertEquals(ordinaryLease.buffers().bloomBounds(), glow);
                }
                for (var pass : ordinaryLease.buffers().builders().keySet()) {
                    var buffer = ordinaryLease.buffers().builders().get(pass);
                    int count = buffer.getVertexCount() * 7;
                    assertEquals(24 * 7, count);
                    assertArrayEquals(ints(buffer.getByteBuffer(), count), ints(packedLease.buffers().packed().get(pass), count));
                    assertArrayEquals(ints(buffer.getByteBuffer(), count), ints(gpu.mapped.get(pass), count));
                }
                assertEquals(2, mappedLease.buffers().gpu().size());
            } finally {
                ordinaryTask.retire();
                packedTask.retire();
                mappedTask.retire();
                gpu.retire(mapped.owner());
                ordinaryLease.close();
                packedLease.close();
                mappedLease.close();
            }
        } finally {
            gpu.close();
            builders.close();
            direct.close();
        }
    }

    @Test
    void abortedChildPassLeavesTheNextAnimationFrameIdenticalToAFreshBake() throws Exception {
        var client = new ModelClientThread(Thread.currentThread(), Runnable::run);
        var resources = resources(ANIMATIONS);
        resources.put(GEO, """
            {"format_version":"1.12.0","minecraft:geometry":[{"description":{"identifier":"geometry.rotated","texture_width":64,"texture_height":64},
            "bones":[{"name":"root","pivot":[0,0,0],"cubes":[{"origin":[0,0,0],"size":[16,16,16],"uv":[0,0]}]},
            {"name":"bloom_child","parent":"root","pivot":[0,16,0],"rotation":[0,0,45],"cubes":[{"origin":[0,16,0],"size":[16,16,16],"uv":[0,0]}]}]}]}
            """);
        var interrupted = new IllegalStateException("child mapping failed");
        try (var builders = new ModelBufferPool(); var direct = new DirectVertexBufferPool();
             var assets = new ModelAssets(client, resources, root); var gpu = new CpuUploader(client) {
            @Override
            public Ticket tryMap(GeckoRenderRequest request, MachineRenderPass pass, int capacity) {
                if (pass == MachineRenderPass.BLOOM) throw interrupted;
                return super.tryMap(request, pass, capacity);
            }
        }) {
            assets.select(List.of(GEO, TEXTURE, ANIMATION));
            var first = request(assets, new GeckoRenderRequest.Owner(), GeckoModelBaker.BakeMode.ANIMATED_ONLY, List.of("move"), 0);
            var next = BModelFixtures.change(first, first.layers(), 1);
            var instance = new GeckoGeoModelInstances.Instance(first, assets, new GeckoModelBaker());
            var failed = new GeckoModelBuildTask(first, instance, assets, builders, direct, client, gpu, true);
            var resumed = new GeckoModelBuildTask(next, instance, assets, builders, direct, client, gpu, false);
            var fresh = task(next, assets, builders, direct, client, gpu, false);
            try {
                failed.run();
                assertSame(interrupted, failed.failure());
                resumed.run();
                fresh.run();
                assertNull(resumed.failure());
                assertNull(fresh.failure());
                try (var actual = Objects.requireNonNull(resumed.borrow()); var expected = Objects.requireNonNull(fresh.borrow())) {
                    assertEquals(expected.buffers().packed(), actual.buffers().packed());
                }
            } finally {
                failed.retire();
                resumed.retire();
                fresh.retire();
            }
        }
    }

    @Test
    void oneFailedMappedPassRejectsTheWholeTaskAndReleasesEverySuccessfulAndPendingPass() throws Exception {
        var client = new ModelClientThread(Thread.currentThread(), Runnable::run);
        var resources = resources(ANIMATIONS);
        resources.put(GEO, TWO_PASSES);
        var builders = new ModelBufferPool();
        var direct = new DirectVertexBufferPool();
        var gpu = new CpuUploader(client);
        gpu.failUnmapId = 2;
        try (var assets = new ModelAssets(client, resources, root)) {
            assets.select(List.of(GEO, TEXTURE, ANIMATION));
            var request = request(assets, new GeckoRenderRequest.Owner(), GeckoModelBaker.BakeMode.ANIMATED_ONLY, List.of("move"), 0);
            var task = task(request, assets, builders, direct, client, gpu, true);
            task.run();
            assertInstanceOf(IllegalStateException.class, task.failure());
            assertNull(task.borrow());
            task.retire();
            gpu.retire(request.owner());
            assertEquals(1, gpu.unmaps.get(1));
            assertEquals(1, gpu.unmaps.get(2));
            assertEquals(1, gpu.deletes.get(1));
            assertEquals(1, gpu.deletes.get(2));
        } finally {
            gpu.close();
            builders.close();
            direct.close();
        }
    }

    @Test
    void aRejectedFinishWakeupKeepsTheOriginalTicketUntilOwnerAbortConfirmsUnmap() throws Exception {
        var queue = new LinkedBlockingQueue<Runnable>();
        var dispatches = new AtomicInteger();
        var rejection = new RejectedExecutionException("first finish rejected");
        var client = new ModelClientThread(Thread.currentThread(), action -> {
            if (dispatches.incrementAndGet() == 2) throw rejection;
            queue.add(action);
        });
        var resources = resources(ANIMATIONS);
        var builders = new ModelBufferPool();
        var direct = new DirectVertexBufferPool();
        var gpu = new CpuUploader(client);
        try (var assets = new ModelAssets(client, resources, root)) {
            assets.select(List.of(GEO, TEXTURE, ANIMATION));
            var request = request(assets, new GeckoRenderRequest.Owner(), GeckoModelBaker.BakeMode.ANIMATED_ONLY, List.of("move"), 0);
            var task = task(request, assets, builders, direct, client, gpu, true);
            var worker = Thread.ofPlatform().start(task);
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
            while (worker.isAlive() && System.nanoTime() < deadline) {
                var action = queue.poll(10, TimeUnit.MILLISECONDS);
                if (action != null) action.run();
            }
            worker.join(1000);
            client.drain();
            assertFalse(worker.isAlive());
            assertSame(rejection, task.failure());
            assertNull(task.borrow());
            assertEquals(1, gpu.unmaps.get(1));
            gpu.retire(request.owner());
            assertEquals(1, gpu.deletes.get(1));
        } finally {
            gpu.close();
            builders.close();
            direct.close();
        }
    }

    static final class CapturingUploader extends CpuUploader {
        final Map<MachineRenderPass, ByteBuffer> mapped = new Object2ObjectOpenHashMap<>();
        ByteBuffer latest;

        CapturingUploader(ModelClientThread client) {
            super(client);
        }

        @Override
        protected ByteBuffer mapBuffer(int id, int capacity) {
            latest = super.mapBuffer(id, capacity);
            return latest;
        }

        @Override
        public Ticket tryMap(GeckoRenderRequest request, MachineRenderPass pass, int capacity) {
            var ticket = super.tryMap(request, pass, capacity);
            if (ticket != null) mapped.put(pass, latest);
            return ticket;
        }
    }
}
