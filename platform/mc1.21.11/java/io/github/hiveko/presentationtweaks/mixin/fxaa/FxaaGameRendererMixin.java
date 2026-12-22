package io.github.hiveko.presentationtweaks.mixin.fxaa;

import io.github.hiveko.presentationtweaks.fxaa.FxaaCompat;
import io.github.hiveko.presentationtweaks.fxaa.FxaaGame;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * FXAA: runs on the finished scene, after the fog has ended the world frame and before the HUD is drawn, so
 * the HUD stays sharp. The FXAA result stands in for the main picture from then on; at the start of the next frame
 * the main target gets its own colour texture back. Left out while Salt's Anti Aliasing is installed.
 */
@Mixin(GameRenderer.class)
public abstract class FxaaGameRendererMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void presentationTweaks$giveBackMainPicture(CallbackInfo ci) {
        FxaaCompat.beginFrame();
        FxaaGame.setWorldDrawn(false);
    }

    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void presentationTweaks$worldDrawn(CallbackInfo ci) {
        FxaaGame.setWorldDrawn(true);
    }

    @Inject(method = "render",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/render/GuiRenderer;render(Lcom/mojang/blaze3d/buffers/GpuBufferSlice;)V"))
    private void presentationTweaks$fxaa(CallbackInfo ci) {
        FxaaCompat.afterWorld((GameRenderer) (Object) this);
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void presentationTweaks$frameFinished(CallbackInfo ci) {
        FxaaCompat.endFrame();
    }

    @Inject(method = "close", at = @At("HEAD"))
    private void presentationTweaks$releaseOnClose(CallbackInfo ci) {
        FxaaCompat.close();
    }
}
