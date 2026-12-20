package io.github.hiveko.presentationtweaks.mixin.fxaa;

import com.mojang.blaze3d.pipeline.RenderTarget;
import io.github.hiveko.presentationtweaks.fxaa.FxaaCompat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * FXAA (26.4): before the main target destroys its textures (resize, format change by another mod, shutdown) it
 * gets its own colour texture back, so it never destroys the FXAA result in place of its own texture.
 */
@Mixin(RenderTarget.class)
public abstract class FxaaRenderTargetMixin {
    @Inject(method = "destroyBuffers", at = @At("HEAD"))
    private void presentationTweaks$giveBackBeforeDestroy(CallbackInfo ci) {
        FxaaCompat.beforeDestroy((RenderTarget) (Object) this);
    }
}
