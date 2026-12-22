package io.github.hiveko.presentationtweaks.mixin.fxaa;

import net.minecraft.client.gui.render.state.GuiRenderState;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** FXAA (1.21.11): this frame's collected HUD, to find the vignette in it (see FxaaVignette). */
@Mixin(GameRenderer.class)
public interface GameRendererHudAccessor {
    @Accessor("guiRenderState")
    GuiRenderState presentationTweaks$guiRenderState();
}
