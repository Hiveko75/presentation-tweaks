package io.github.hiveko.presentationtweaks.mixin.msaa;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderTarget;
import io.github.hiveko.presentationtweaks.msaa.SceneMsaa;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Switches the world over to the multisampled picture and back. */
@Mixin(GameRenderer.class)
public abstract class MsaaGameRendererMixin {
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel()V"))
    private void presentationTweaks$worldWithSamples(GameRenderer renderer, Operation<Void> renderLevel) {
        SceneMsaa.begin(renderer);
        try {
            renderLevel.call(renderer);
        } finally {
            // Normally already done right after the world; this covers a world that ended early.
            SceneMsaa.end();
        }
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/renderer/LevelRenderer;render(Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;ZLnet/minecraft/client/renderer/state/level/CameraRenderState;Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;Z)V"))
    private void presentationTweaks$afterWorld(CallbackInfo ci) {
        SceneMsaa.end();
    }

    @Inject(method = "mainRenderTarget", at = @At("HEAD"), cancellable = true)
    private void presentationTweaks$sceneTarget(CallbackInfoReturnable<RenderTarget> cir) {
        RenderTarget scene = SceneMsaa.sceneTarget();
        if (scene != null) cir.setReturnValue(scene);
    }

    @Inject(method = "close", at = @At("HEAD"))
    private void presentationTweaks$releaseOnClose(CallbackInfo ci) {
        SceneMsaa.release();
    }
}
