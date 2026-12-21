package io.github.hiveko.presentationtweaks.mixin.fxaa;

import io.github.hiveko.presentationtweaks.fxaa.FxaaCompat;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * FXAA (26.4): the HUD drawer leaves out the one vignette element that this frame's FXAA pass has already applied
 * (see FxaaVignette). Every other element, and the vignette in every frame where FXAA did not take it, is drawn as
 * the game draws it.
 */
@Mixin(GuiRenderer.class)
public abstract class FxaaGuiRendererMixin {
    @Inject(method = "addElementToMesh", at = @At("HEAD"), cancellable = true)
    private void presentationTweaks$vignetteAlreadyApplied(GuiElementRenderState element, CallbackInfo ci) {
        if (FxaaCompat.tookVignette(element)) ci.cancel();
    }
}
