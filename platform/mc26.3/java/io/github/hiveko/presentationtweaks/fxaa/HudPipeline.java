package io.github.hiveko.presentationtweaks.fxaa;

import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.BlitRenderState;

final class HudPipeline {
    private HudPipeline() {}

    static boolean vignette(BlitRenderState blit) {
        return blit.pipeline() == RenderPipelines.VIGNETTE;
    }
}
