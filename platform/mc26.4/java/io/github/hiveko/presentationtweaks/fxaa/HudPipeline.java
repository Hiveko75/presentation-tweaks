package io.github.hiveko.presentationtweaks.fxaa;

import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.state.gui.BlitRenderState;

final class HudPipeline {
    private HudPipeline() {}

    static boolean vignette(BlitRenderState blit) {
        return blit.pipeline() == GuiPipeline.VIGNETTE;
    }
}
