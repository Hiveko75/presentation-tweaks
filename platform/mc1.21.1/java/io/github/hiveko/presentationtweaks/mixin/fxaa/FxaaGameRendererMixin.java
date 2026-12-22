package io.github.hiveko.presentationtweaks.mixin.fxaa;

import io.github.hiveko.presentationtweaks.fxaa.FxaaCompat;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * FXAA (1.21.1): runs on the finished scene, after the game's own post effects and right before the game binds the
 * main target again to draw the HUD, so the HUD stays sharp. Left out while Salt's Anti Aliasing is installed.
 */
@Mixin(GameRenderer.class)
public abstract class FxaaGameRendererMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void presentationTweaks$beginFrame(CallbackInfo ci) {
        FxaaCompat.beginFrame();
    }

    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void presentationTweaks$worldDrawn(CallbackInfo ci) {
        FxaaCompat.worldDrawn();
    }

    @Inject(method = "render",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/pipeline/RenderTarget;bindWrite(Z)V"))
    private void presentationTweaks$fxaa(CallbackInfo ci) {
        FxaaCompat.afterWorld();
    }

    @Inject(method = "close", at = @At("HEAD"))
    private void presentationTweaks$releaseOnClose(CallbackInfo ci) {
        FxaaCompat.close();
    }
}
