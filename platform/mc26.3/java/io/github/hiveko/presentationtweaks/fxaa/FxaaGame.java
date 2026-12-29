package io.github.hiveko.presentationtweaks.fxaa;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.BlitRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;

/**
 * What {@link FxaaPostEffect} and {@link FxaaVignette} need from the game and Minecraft 26.3 names in its own way.
 */
public final class FxaaGame {
    private FxaaGame() {}

    /** Whether this frame draws the world. */
    static boolean worldDrawn(GameRenderer renderer) {
        return renderer.gameRenderState().shouldRenderLevel;
    }

    /** The game's main picture. */
    static RenderTarget mainTarget(GameRenderer renderer) {
        return renderer.mainRenderTarget();
    }

    /** An 8-bit picture of this size, without depth. */
    static TextureTarget newResultTarget(String label, int width, int height) {
        return new TextureTarget(label, width, height, GpuFormat.RGBA8_UNORM, null);
    }

    /**
     * The one vignette picture of this frame's HUD if it is drawn the way the game draws it, otherwise null. The game
     * draws it before everything else. When another mod has put an element before it, that element has to be darkened
     * by it too, which the FXAA pass cannot do: then the game draws the vignette itself.
     */
    static BlitRenderState firstVignette(GameRenderer renderer) {
        GuiRenderState hud = renderer.gameRenderState().guiRenderState;
        var search = new VignetteFinder<BlitRenderState>();
        hud.forEachElement(element -> search.visit(
                element instanceof BlitRenderState blit && blit.pipeline() == RenderPipelines.VIGNETTE ? blit : null),
                GuiRenderState.TraverseRange.ALL);
        return search.firstOnly();
    }

    static boolean linear(BlitRenderState blit) {
        GpuSampler sampler = blit.textureSetup().sampler0();
        return sampler == null || sampler.getMagFilter() == FilterMode.LINEAR;
    }
}
