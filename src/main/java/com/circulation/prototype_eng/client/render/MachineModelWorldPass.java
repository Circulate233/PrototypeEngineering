package com.circulation.prototype_eng.client.render;

import com.dhj.actinium.render.RenderWorldRecursionGuard;
import com.gtnewhorizons.angelica.api.world.WorldDrawStage;
import dhj.embeddedt.embeddium.api.shader.ShaderProviderHolder;
import net.minecraft.client.renderer.culling.ICamera;
import org.jetbrains.annotations.Nullable;

import java.util.function.Consumer;

/** Owns the pass-zero camera until the corresponding machine batch has been consumed. */
public final class MachineModelWorldPass {
    private final Consumer<ICamera> flush;
    private final Runnable discard;
    private @Nullable ICamera camera;
    private boolean staged;
    private long stagedView;
    private boolean collecting;
    private int depth;

    public MachineModelWorldPass(Consumer<ICamera> flush, Runnable discard) {
        this.flush = flush;
        this.discard = discard;
    }

    public void registerActinium() {
        if (!staged) new ActiniumDrawer(this).register();
    }

    public void begin(int pass, ICamera view) {
        if (depth != 0) {
            depth++;
            return;
        }
        long viewId = staged && pass == 0 ? ActiniumDrawer.viewId() : 0;
        collecting = pass == 0 && (!staged || viewId != 0);
        if (collecting) {
            endView();
            stagedView = viewId;
            camera = view;
        }
        depth = 1;
    }

    @Nullable ICamera collectionCamera() {
        return depth == 1 && collecting ? camera : null;
    }

    boolean currentView() {
        return !staged || (stagedView != 0 && stagedView == ActiniumDrawer.viewId());
    }

    public void afterBatch() {
        if (!staged && collectionCamera() != null) draw();
    }

    public void end(boolean success) {
        if (--depth != 0 || !collecting) return;
        collecting = false;
        if (!success || (!staged && camera != null)) endView();
    }

    private void draw() {
        var view = camera;
        if (view == null) return;
        camera = null;
        flush.accept(view);
    }

    public void endView() {
        if (depth != 0 || (staged && ActiniumDrawer.secondaryView())) return;
        stagedView = 0;
        try {
            if (camera != null) {
                camera = null;
                discard.run();
            }
        } finally {
            MachineModelBloom.clear();
        }
    }

    record ActiniumDrawer(MachineModelWorldPass owner) implements WorldDrawStage.Drawer {
        void register() {
            WorldDrawStage.register(this);
            owner.staged = true;
        }

        private static boolean secondaryView() {
            return RenderWorldRecursionGuard.isNested() || ShaderProviderHolder.isShadowPass();
        }

        private static long viewId() {
            return ShaderProviderHolder.isShadowPass() ? 0 : RenderWorldRecursionGuard.outerPassId();
        }

        @Override
        public boolean drawsInPass(int pass) {
            return pass == 0;
        }

        @Override
        public void draw(int pass, float partialTicks) {
            if (owner.currentView()) owner.draw();
        }
    }
}
