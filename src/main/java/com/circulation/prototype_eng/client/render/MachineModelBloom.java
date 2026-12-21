package com.circulation.prototype_eng.client.render;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.culling.ICamera;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.fml.common.Loader;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * The two native post-processing draws share forks; retirement cannot return their buffers between phases.
 */
public final class MachineModelBloom {
    private static final MachineModelPasses.Workspace PASS_WORKSPACE = new MachineModelPasses.Workspace();
    private static ObjectArrayList<Batch> pending = new ObjectArrayList<>();
    private static ObjectArrayList<Batch> reusable;
    private static boolean secondPhase;
    private static boolean submitted;

    private MachineModelBloom() {
    }

    public static boolean enabled() {
        boolean lumenized = Loader.isModLoaded("lumenized");
        return (lumenized || Loader.isModLoaded("gregtech")) && GregTechMachineBloomHooks.available(lumenized);
    }

    static boolean requestNativeBloom() {
        return enabled() && GregTechMachineBloomHooks.register();
    }

    /** Returns false only when visible geometry needs the immediate fullbright path. */
    static boolean submit(ModelBuildCache cache, List<MachineModelPasses.Entry> entries, Runnable revoke,
                          @Nullable ICamera frustum, BooleanSupplier requestBloom) {
        ObjectArrayList<MachineModelPasses.Entry> retained = null;
        try {
            for (int index = 0; index < entries.size(); index++) {
                var entry = entries.get(index);
                if (!entry.hasVisibleBloom(frustum)) continue;
                if (retained == null) {
                    if (!requestBloom.getAsBoolean()) return false;
                    retained = new ObjectArrayList<>();
                }
                var lease = entry.lease().fork();
                try {
                    retained.add(new MachineModelPasses.Entry(lease, entry.center(), entry.current(), entry.combinedLight()));
                } catch (RuntimeException | Error failure) {
                    try {
                        lease.close();
                    } catch (RuntimeException | Error cleanup) {
                        failure.addSuppressed(cleanup);
                    }
                    throw failure;
                }
            }
            if (retained != null) {
                pending.add(new Batch(cache, retained, revoke));
                submitted = true;
            }
            return true;
        } catch (RuntimeException | Error failure) {
            if (retained == null) throw failure;
            for (int index2 = 0; index2 < retained.size(); index2++) {
                var entry = retained.get(index2);
                try {
                    entry.lease().close();
                } catch (RuntimeException | Error cleanup) {
                    failure.addSuppressed(cleanup);
                }
            }
            throw failure;
        }
    }

    static boolean hasPending() {
        return !pending.isEmpty();
    }

    // Lumenized checks ticket validity again after the second draw has released the leases.
    static boolean submittedThisView() {
        return submitted;
    }

    static void draw(Vec3d camera) {
        Throwable failure = null;
        boolean pushed = false;
        try {
            GlStateManager.pushMatrix();
            pushed = true;
            GlStateManager.translate(-camera.x, -camera.y, -camera.z);
            for (int index = 0; index < pending.size(); index++) {
                var batch = pending.get(index);
                MachineModelPasses.drawBloom(batch.cache, batch.entries, camera, PASS_WORKSPACE);
            }
        } catch (RuntimeException | Error exception) {
            failure = exception;
        }
        if (pushed) try {
            GlStateManager.popMatrix();
        } catch (RuntimeException | Error cleanup) {
            failure = BuiltModelBuffers.append(failure, cleanup);
        }
        try {
            finishPhase(failure == null);
        } catch (RuntimeException | Error cleanup) {
            failure = BuiltModelBuffers.append(failure, cleanup);
        }
        BuiltModelBuffers.rethrow(failure);
    }

    static void finishPhase(boolean success) {
        if (success) {
            if (secondPhase) releaseBatches();
            else secondPhase = true;
            return;
        }
        Throwable failure = null;
        // Capture the batch identities before a revocation callback can mutate the pending queue.

        var elements = new ObjectArrayList<>(pending);
        for (int index3 = 0; index3 < elements.size(); index3++) {
            var batch = elements.get(index3);
            try {
                batch.revoke.run();
            } catch (RuntimeException | Error cleanup) {
                failure = BuiltModelBuffers.append(failure, cleanup);
            }
        }

        try {
            clear();
        } catch (RuntimeException | Error cleanup) {
            failure = BuiltModelBuffers.append(failure, cleanup);
        }
        BuiltModelBuffers.rethrow(failure);
    }

    /**
     * Frame end also releases a skipped second phase, before any next frame begins.
     */
    public static void clear() {
        submitted = false;
        releaseBatches();
    }

    private static void releaseBatches() {
        if (pending.isEmpty()) {
            secondPhase = false;
            return;
        }
        var old = pending;
        pending = reusable == null ? new ObjectArrayList<>(old.size()) : reusable;
        reusable = null;
        secondPhase = false;
        Throwable failure = null;
        for (int index4 = 0; index4 < old.size(); index4++) {
            var batch = old.get(index4);
            for (int index1 = 0; index1 < batch.entries.size(); index1++) {
                var entry = batch.entries.get(index1);
                try {
                    entry.lease().close();
                } catch (RuntimeException | Error exception) {
                    failure = BuiltModelBuffers.append(failure, exception);
                }
            }
        }
        old.clear();
        if (reusable == null) reusable = old;
        BuiltModelBuffers.rethrow(failure);
    }

    private record Batch(ModelBuildCache cache, List<MachineModelPasses.Entry> entries, Runnable revoke) {
    }
}
