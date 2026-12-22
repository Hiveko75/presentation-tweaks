package io.github.hiveko.presentationtweaks.mixin.fxaa;

import com.mojang.blaze3d.pipeline.RenderTarget;
import io.github.hiveko.presentationtweaks.fxaa.FxaaCompat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * FXAA (1.21.1): when the main target destroys its textures (resize, format change by another mod, shutdown), the
 * second picture FXAA writes goes with them and is made anew in the new size and format.
 */
@Mixin(RenderTarget.class)
public abstract class FxaaRenderTargetMixin {
    @Inject(method = "destroyBuffers", at = @At("HEAD"))
    private void presentationTweaks$dropSecondPicture(CallbackInfo ci) {
        FxaaCompat.beforeDestroy((RenderTarget) (Object) this);
    }
}
