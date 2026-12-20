package io.github.hiveko.presentationtweaks.mixin.msaa;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import io.github.hiveko.presentationtweaks.msaa.SceneMsaa;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** While the world is drawn, the main target hands out the multisampled picture's textures. */
@Mixin(RenderTarget.class)
public abstract class MsaaRenderTargetMixin {
    @Inject(method = "getColorTexture", at = @At("HEAD"), cancellable = true)
    private void presentationTweaks$sceneColor(CallbackInfoReturnable<GpuTexture> cir) {
        RenderTarget scene = SceneMsaa.mapped((RenderTarget) (Object) this);
        if (scene != null) cir.setReturnValue(scene.getColorTexture());
    }

    @Inject(method = "getColorTextureView", at = @At("HEAD"), cancellable = true)
    private void presentationTweaks$sceneColorView(CallbackInfoReturnable<GpuTextureView> cir) {
        RenderTarget scene = SceneMsaa.mapped((RenderTarget) (Object) this);
        if (scene != null) cir.setReturnValue(scene.getColorTextureView());
    }

    @Inject(method = "getDepthTexture", at = @At("HEAD"), cancellable = true)
    private void presentationTweaks$sceneDepth(CallbackInfoReturnable<GpuTexture> cir) {
        RenderTarget scene = SceneMsaa.mapped((RenderTarget) (Object) this);
        if (scene != null) cir.setReturnValue(scene.getDepthTexture());
    }

    @Inject(method = "getDepthTextureView", at = @At("HEAD"), cancellable = true)
    private void presentationTweaks$sceneDepthView(CallbackInfoReturnable<GpuTextureView> cir) {
        RenderTarget scene = SceneMsaa.mapped((RenderTarget) (Object) this);
        if (scene != null) cir.setReturnValue(scene.getDepthTextureView());
    }

    @Inject(method = "copyDepthFrom", at = @At("HEAD"), cancellable = true)
    private void presentationTweaks$noDepthCopyIntoTheScene(RenderTarget source, CallbackInfo ci) {
        if (SceneMsaa.skipDepthCopy((RenderTarget) (Object) this, source)) ci.cancel();
    }
}
