package com.circulation.prototype_eng.mixin.client;

import com.circulation.prototype_eng.PrototypeEngineering;
import com.circulation.prototype_eng.client.render.MachineControllerRenderer;
import com.circulation.prototype_eng.proxy.ClientProxy;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.culling.ICamera;
import net.minecraft.entity.Entity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraftforge.client.MinecraftForgeClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RenderGlobal.class)
public abstract class RenderGlobalMachineModelsMixin {
    @WrapMethod(method = "renderEntities")
    private void prototype_eng$collect(Entity view, ICamera camera, float partialTicks, Operation<Void> original) {
        var models = ((ClientProxy) PrototypeEngineering.proxy).machineModelPass();
        models.begin(MinecraftForgeClient.getRenderPass(), camera);
        try {
            original.call(view, camera, partialTicks);
        } catch (RuntimeException | Error failure) {
            try {
                models.end(false);
            } catch (RuntimeException | Error cleanup) {
                failure.addSuppressed(cleanup);
            }
            throw failure;
        }
        models.end(true);
    }

    @Inject(method = "renderEntities", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/tileentity/TileEntityRendererDispatcher;drawBatch(I)V", shift = At.Shift.AFTER, remap = false))
    private void prototype_eng$afterBatch(Entity view, ICamera camera, float partialTicks, CallbackInfo callback) {
        ((ClientProxy) PrototypeEngineering.proxy).machineModelPass().afterBatch();
    }

    @Redirect(method = "renderEntities", at = @At(value = "INVOKE", target = "Lnet/minecraft/tileentity/TileEntity;getRenderBoundingBox()Lnet/minecraft/util/math/AxisAlignedBB;", remap = false), require = 2)
    private AxisAlignedBB prototype_eng$typedModelBounds(TileEntity tile) {
        return MachineControllerRenderer.nativeBounds(tile);
    }
}
