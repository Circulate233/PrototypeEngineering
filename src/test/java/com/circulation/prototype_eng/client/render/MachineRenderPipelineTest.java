package com.circulation.prototype_eng.client.render;

import com.circulation.prototype_eng.api.client.render.MachineRenderPass;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import net.minecraft.client.renderer.culling.ICamera;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.ByteBuffer;
import java.nio.file.Path;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MachineRenderPipelineTest {
    private static final Runnable NO_REVOKE = () -> {};

    @TempDir
    Path root;

    private BuiltModelBuffers buffers(ModelClientThread client, AtomicInteger releases) {
        var packed = new EnumMap<MachineRenderPass, ByteBuffer>(MachineRenderPass.class);
        for (var pass : MachineRenderPass.VALUES) packed.put(pass, ByteBuffer.allocateDirect(4 * ReusableModelVboUploader.STRIDE));
        return new BuiltModelBuffers(BlockPos.ORIGIN, Map.of(), packed, Map.of(), new ModelBufferPool(), new DirectVertexBufferPool(), client, releases::incrementAndGet);
    }

    @Test
    void onlyCurrentVisibleBloomRequestsATicketAndRetainsItsBuffers() throws Exception {
        var client = new ModelClientThread(Thread.currentThread(), Runnable::run);
        var released = new AtomicInteger();
        var requests = new AtomicInteger();
        var whole = new AxisAlignedBB(-10, -1, -1, 10, 1, 1);
        var glow = new AxisAlignedBB(4, 0, 0, 5, 1, 1);
        var visible = new AtomicBoolean(false);
        ICamera frustum = new ICamera() {
            @Override
            public boolean isBoundingBoxInFrustum(@NotNull AxisAlignedBB box) {
                assertSame(glow, box);
                return visible.get();
            }

            @Override
            public void setPosition(double x, double y, double z) {
                throw new AssertionError("The renderer owns the camera");
            }
        };
        try (var assets = new ModelAssets(client, BModelFixtures.resources("{}"), root);
             var cache = new ModelBuildCache(client, assets, new ModelBuildExecutor(1), new ModelBufferPool(),
                 new DirectVertexBufferPool(), new BModelFixtures.CpuUploader(client), false)) {
            for (var pass : MachineRenderPass.VALUES) {
                var buffers = new BuiltModelBuffers(BlockPos.ORIGIN, Map.of(),
                    Map.of(pass, ByteBuffer.allocateDirect(4 * ReusableModelVboUploader.STRIDE)), Map.of(),
                    new ModelBufferPool(), new DirectVertexBufferPool(), client, released::incrementAndGet, null, null, whole, glow);
                int before = released.get();
                try (var lease = Objects.requireNonNull(buffers.borrow())) {
                    buffers.retire();
                    var entries = List.of(new MachineModelPasses.Entry(lease, Vec3d.ZERO, () -> true));
                    visible.set(false);
                    assertTrue(MachineModelBloom.submit(cache, entries, NO_REVOKE, frustum, () -> {
                        throw new AssertionError("No visible glow");
                    }));
                    visible.set(true);
                    var stale = new MachineModelPasses.Entry(lease, Vec3d.ZERO, () -> false);
                    assertTrue(MachineModelBloom.submit(cache, List.of(stale), NO_REVOKE, frustum, () -> {
                        throw new AssertionError("Stale model");
                    }));
                    assertFalse(MachineModelBloom.hasPending());
                    assertFalse(MachineModelBloom.submittedThisView());
                    boolean bloom = pass == MachineRenderPass.BLOOM || pass == MachineRenderPass.BLOOM_TRANSPARENT;
                    assertEquals(!bloom, MachineModelBloom.submit(cache, entries, NO_REVOKE, frustum, () -> false));
                    assertFalse(MachineModelBloom.hasPending());
                    assertTrue(MachineModelBloom.submit(cache, entries, NO_REVOKE, frustum, () -> {
                        requests.incrementAndGet();
                        return true;
                    }));
                    assertEquals(bloom, MachineModelBloom.hasPending());
                }
                assertEquals(before + (MachineModelBloom.hasPending() ? 0 : 1), released.get());
                MachineModelBloom.clear();
                assertEquals(before + 1, released.get());
            }
            assertEquals(2, requests.get());
        } finally {
            MachineModelBloom.clear();
        }
    }

    @Test
    void failingVisibilityCheckReleasesEarlierForksWithoutPublishingAPartialBatch() throws Exception {
        var client = new ModelClientThread(Thread.currentThread(), Runnable::run);
        var releases = new AtomicInteger();
        try (var assets = new ModelAssets(client, BModelFixtures.resources("{}"), root);
             var cache = new ModelBuildCache(client, assets, new ModelBuildExecutor(1), new ModelBufferPool(),
                 new DirectVertexBufferPool(), new BModelFixtures.CpuUploader(client), false)) {
            var result = buffers(client, releases);
            try (var input = Objects.requireNonNull(result.borrow())) {
                result.retire();
                var failure = new IllegalStateException("View was withdrawn");
                var entries = List.of(new MachineModelPasses.Entry(input, Vec3d.ZERO, () -> true),
                    new MachineModelPasses.Entry(input, Vec3d.ZERO, () -> { throw failure; }));
                assertSame(failure, assertThrows(IllegalStateException.class,
                    () -> MachineModelBloom.submit(cache, entries, NO_REVOKE, null, () -> true)));
                assertFalse(MachineModelBloom.hasPending());
                assertFalse(MachineModelBloom.submittedThisView());
                assertEquals(0, releases.get());
            }
            assertEquals(1, releases.get());
        } finally {
            MachineModelBloom.clear();
        }
    }

    @Test
    void transparentBothKindsUseActualCenterDistanceAndRecheckCapturedCurrentViews() {
        var client = new ModelClientThread(Thread.currentThread(), Runnable::run);
        var result = buffers(client, new AtomicInteger());
        try (var lease = Objects.requireNonNull(result.borrow())) {
            var near = new MachineModelPasses.Entry(lease, new Vec3d(1, 0, 0), () -> true);
            var far = new MachineModelPasses.Entry(lease, new Vec3d(8, 0, 0), () -> true);
            var revoked = new MachineModelPasses.Entry(lease, new Vec3d(32, 0, 0), () -> false);
            var entries = List.of(near, revoked, far);
            assertEquals(List.of(near, far), MachineModelPasses.selected(entries, Vec3d.ZERO, MachineRenderPass.DEFAULT));
            assertEquals(List.of(far, near), MachineModelPasses.selected(entries, Vec3d.ZERO, MachineRenderPass.TRANSPARENT));
            assertEquals(List.of(far, near), MachineModelPasses.selected(entries, Vec3d.ZERO, MachineRenderPass.BLOOM_TRANSPARENT));
            var previewEye = new Vec3d(16, 0, 0);
            assertEquals(List.of(near, far), MachineModelPasses.selected(entries, previewEye, MachineRenderPass.TRANSPARENT));
            assertEquals(List.of(near, far), MachineModelPasses.selected(entries, previewEye, MachineRenderPass.BLOOM_TRANSPARENT));
        } finally {
            result.retire();
        }
    }

    @Test
    void opaqueGroupsCanReorderButTransparentRunsCannotCrossAnInterveningLightChange() {
        var client = new ModelClientThread(Thread.currentThread(), Runnable::run);
        var result = buffers(client, new AtomicInteger());
        try (var lease = Objects.requireNonNull(result.borrow())) {
            var entries = List.of(
                new MachineModelPasses.Entry(lease, new Vec3d(2, 0, 0), () -> true, 0),
                new MachineModelPasses.Entry(lease, new Vec3d(4, 0, 0), () -> true, 0),
                new MachineModelPasses.Entry(lease, new Vec3d(3, 0, 0), () -> true, 16),
                new MachineModelPasses.Entry(lease, new Vec3d(1, 0, 0), () -> true, 0));
            assertEquals(2, new MachineModelPasses.Workspace().collect(entries, Vec3d.ZERO, MachineRenderPass.DEFAULT, false));
            assertEquals(3, new MachineModelPasses.Workspace().collect(entries, Vec3d.ZERO, MachineRenderPass.TRANSPARENT, false));
            assertEquals(1, new MachineModelPasses.Workspace().collect(entries, Vec3d.ZERO, MachineRenderPass.BLOOM_TRANSPARENT, true));
        } finally {
            result.retire();
        }
    }

    @Test
    void twoNativePhasesKeepTheSameReaderUntilTheSecondCallbackThenReleaseItOnce() throws Exception {
        phaseLifetime(2);
    }

    @Test
    void zeroAndOneCallbackFramesReleaseReadersAtTheirExplicitFrameEnd() throws Exception {
        phaseLifetime(0);
        phaseLifetime(1);
    }

    private void phaseLifetime(int callbacks) throws Exception {
        var client = new ModelClientThread(Thread.currentThread(), Runnable::run);
        var releases = new AtomicInteger();
        try (var assets = new ModelAssets(client, BModelFixtures.resources("{}"), root);
             var cache = new ModelBuildCache(client, assets, new ModelBuildExecutor(1), new ModelBufferPool(), new DirectVertexBufferPool(), new BModelFixtures.CpuUploader(client), false)) {
            var result = buffers(client, releases);
            var input = Objects.requireNonNull(result.borrow());
            var ordinaryReleases = new AtomicInteger();
            var ordinary = new BuiltModelBuffers(BlockPos.ORIGIN, Map.of(),
                Map.of(MachineRenderPass.DEFAULT, ByteBuffer.allocateDirect(4 * ReusableModelVboUploader.STRIDE)), Map.of(),
                new ModelBufferPool(), new DirectVertexBufferPool(), client, ordinaryReleases::incrementAndGet);
            try (var visible = Objects.requireNonNull(ordinary.borrow())) {
                ordinary.retire();
                assertTrue(MachineModelBloom.submit(cache, List.of(new MachineModelPasses.Entry(visible, Vec3d.ZERO, () -> true),
                    new MachineModelPasses.Entry(input, Vec3d.ZERO, () -> true)), NO_REVOKE, null, () -> true));
            }
            assertEquals(1, ordinaryReleases.get());
            result.retire();
            input.close();
            assertEquals(0, releases.get());
            assertTrue(MachineModelBloom.hasPending());
            for (int phase = 0; phase < callbacks; phase++) {
                MachineModelBloom.finishPhase(true);
                assertEquals(phase == 0 ? 0 : 1, releases.get());
            }
            assertTrue(MachineModelBloom.submittedThisView());
            MachineModelBloom.clear();
            assertFalse(MachineModelBloom.submittedThisView());
            assertEquals(1, releases.get());
            assertFalse(MachineModelBloom.hasPending());
            MachineModelBloom.clear();
            assertEquals(1, releases.get());
        } finally {
            MachineModelBloom.clear();
        }
    }

    @Test
    void lateBloomFailureRevokesOwnedNativeHideAndAttemptsAllCleanupWithoutLosingErrorIdentity() throws Exception {
        var client = new ModelClientThread(Thread.currentThread(), Runnable::run);
        var releases = new AtomicInteger();
        var nativeEntries = new Object2ObjectOpenHashMap<BlockPos, Collection<BlockPos>>();
        var hides = new MachineModelHides() {
            @Override
            protected boolean enabled() {
                return true;
            }

            @Override
            protected Map<BlockPos, Collection<BlockPos>> entries() {
                return nativeEntries;
            }

            @Override
            protected void add(BlockPos pos, Collection<BlockPos> positions) {
                nativeEntries.put(pos, positions);
            }

            @Override
            protected void remove(BlockPos pos) {
                nativeEntries.remove(pos);
            }
        };
        var active = new AtomicBoolean(true);
        var foreignPos = new BlockPos(3, 4, 5);
        var foreign = List.of(foreignPos);
        nativeEntries.put(foreignPos, foreign);
        var hidden = Objects.requireNonNull(hides.acquire(new Object(), new Object(), BlockPos.ORIGIN, List.of(BlockPos.ORIGIN), active::get));
        var cleanupError = new AssertionError("original owner cleanup");
        var secondCleanup = new IllegalStateException("second owner cleanup");
        var attempted = new AtomicInteger();
        try (hides; hidden;
             var assets = new ModelAssets(client, BModelFixtures.resources("{}"), root);
             var cache = new ModelBuildCache(client, assets, new ModelBuildExecutor(1), new ModelBufferPool(), new DirectVertexBufferPool(), new BModelFixtures.CpuUploader(client), false)) {
            var result = buffers(client, releases);
            var input = Objects.requireNonNull(result.borrow());
            var entries = List.of(new MachineModelPasses.Entry(input, Vec3d.ZERO, active::get));
            MachineModelBloom.submit(cache, entries, () -> {
                active.set(false);
                hidden.close();
                attempted.incrementAndGet();
                throw cleanupError;
            }, null, () -> true);
            MachineModelBloom.submit(cache, entries, () -> {
                attempted.incrementAndGet();
                throw secondCleanup;
            }, null, () -> true);
            result.retire();
            input.close();
            assertEquals(0, releases.get());
            assertSame(cleanupError, assertThrows(AssertionError.class, () -> MachineModelBloom.finishPhase(false)));
            assertEquals(2, attempted.get());
            assertArrayEquals(new Throwable[]{secondCleanup}, cleanupError.getSuppressed());
            assertFalse(active.get());
            assertFalse(nativeEntries.containsKey(BlockPos.ORIGIN));
            assertSame(foreign, nativeEntries.get(foreignPos));
            assertEquals(1, releases.get());
            assertFalse(MachineModelBloom.hasPending());
        } finally {
            MachineModelBloom.clear();
        }
    }

    @Test
    void nativeDrawFailureEndsTheWholeDeferredBatchWithoutLeavingAnUnpairedPhase() throws Exception {
        var client = new ModelClientThread(Thread.currentThread(), Runnable::run);
        var releases = new AtomicInteger();
        try (var assets = new ModelAssets(client, BModelFixtures.resources("{}"), root);
             var cache = new ModelBuildCache(client, assets, new ModelBuildExecutor(1), new ModelBufferPool(), new DirectVertexBufferPool(), new BModelFixtures.CpuUploader(client), false)) {
            var result = buffers(client, releases);
            var input = Objects.requireNonNull(result.borrow());
            MachineModelBloom.submit(cache, List.of(new MachineModelPasses.Entry(input, Vec3d.ZERO, () -> true)), NO_REVOKE, null, () -> true);
            result.retire();
            input.close();
            MachineModelBloom.finishPhase(false);
            assertEquals(1, releases.get());
            assertFalse(MachineModelBloom.hasPending());
        } finally {
            MachineModelBloom.clear();
        }
    }
}
