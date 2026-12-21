package com.circulation.prototype_eng.client.render;

import com.dhj.actinium.render.RenderWorldRecursionGuard;
import com.gtnewhorizons.angelica.api.world.WorldDrawStage;
import net.minecraft.client.renderer.culling.ICamera;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraftforge.client.ForgeHooksClient;
import net.minecraftforge.client.MinecraftForgeClient;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MachineModelWorldPassTest {
    private final List<ICamera> drawn = new ArrayList<>();
    private final AtomicInteger discarded = new AtomicInteger();
    private final MachineModelWorldPass models = new MachineModelWorldPass(drawn::add, discarded::incrementAndGet);
    private final ICamera camera = new Camera();

    @Test
    void nestedAndLateBatchesCannotConsumeTheOuterCamera() {
        models.begin(0, camera);
        assertSame(camera, models.collectionCamera());
        models.begin(0, new Camera());
        assertNull(models.collectionCamera());
        models.afterBatch();
        models.end(true);
        assertSame(camera, models.collectionCamera());
        models.afterBatch();
        assertNull(models.collectionCamera());
        models.afterBatch();
        models.end(true);
        models.begin(1, new Camera());
        assertNull(models.collectionCamera());
        models.afterBatch();
        models.end(true);
        assertEquals(List.of(camera), drawn);
        assertEquals(0, discarded.get());
    }

    @Test
    void interruptedOrSkippedBatchesReleaseTheirReadersBeforeTheNextView() {
        models.begin(0, new Camera());
        models.end(false);
        models.begin(0, new Camera());
        models.end(true);
        models.endView();
        models.begin(0, camera);
        models.afterBatch();
        models.end(true);
        assertEquals(2, discarded.get());
        assertEquals(List.of(camera), drawn);
    }

    @Test
    void actiniumConsumesTheCameraOnlyAfterPassZeroEvenWhenVanillaDrawBatchIsBypassed() {
        var drawer = new MachineModelWorldPass.ActiniumDrawer(models);
        int previous = MinecraftForgeClient.getRenderPass();
        drawer.register();
        RenderWorldRecursionGuard.enter();
        try {
            models.begin(0, camera);
            assertSame(camera, models.collectionCamera());
            models.end(true);
            assertNull(models.collectionCamera());
            assertTrue(drawn.isEmpty());
            ForgeHooksClient.setRenderPass(1);
            WorldDrawStage.run(0);
            assertTrue(drawn.isEmpty());
            ForgeHooksClient.setRenderPass(0);
            RenderWorldRecursionGuard.enter();
            try {
                models.begin(0, new Camera());
                assertNull(models.collectionCamera());
                models.end(true);
                assertFalse(models.currentView());
                WorldDrawStage.run(0);
                models.endView();
                assertTrue(drawn.isEmpty());
            } finally {
                RenderWorldRecursionGuard.exit();
            }
            assertTrue(models.currentView());
            WorldDrawStage.run(0);
            WorldDrawStage.run(0);
            assertEquals(List.of(camera), drawn);

            models.begin(0, new Camera());
            models.afterBatch();
            models.end(true);
            assertEquals(List.of(camera), drawn);
            RenderWorldRecursionGuard.exit();
            RenderWorldRecursionGuard.enter();
            assertFalse(models.currentView());
            WorldDrawStage.run(0);
            assertEquals(List.of(camera), drawn);
            models.endView();
            assertEquals(1, discarded.get());
        } finally {
            WorldDrawStage.unregister(drawer);
            RenderWorldRecursionGuard.exit();
            ForgeHooksClient.setRenderPass(previous);
            models.endView();
        }
    }

    private static final class Camera implements ICamera {
        @Override
        public boolean isBoundingBoxInFrustum(@NotNull AxisAlignedBB box) {
            return true;
        }

        @Override
        public void setPosition(double x, double y, double z) {
            throw new AssertionError("Unexpected camera change");
        }
    }
}
