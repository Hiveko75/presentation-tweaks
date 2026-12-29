package io.github.hiveko.presentationtweaks.fxaa;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.BlitRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;

/**
 * What {@link FxaaPostEffect} and {@link FxaaVignette} need from the game and Minecraft 26.2 names in its own way.
 */
public final class FxaaGame {
    public static final String BEFORE_HUD = "Lnet/minecraft/client/renderer/fog/FogRenderer;endFrame()V";
    private static boolean worldDrawn;

    private FxaaGame() {}

    /** Set by the hooks: false before a frame is drawn, true once the game draws the world in it. */
    public static void setWorldDrawn(boolean drawn) {
        worldDrawn = drawn;
    }

    /** Whether this frame draws the world. */
    static boolean worldDrawn(GameRenderer renderer) {
        return worldDrawn;
    }

    /** The game's main picture. */
    static RenderTarget mainTarget(GameRenderer renderer) {
        return renderer.mainRenderTarget();
    }

    /** An 8-bit picture of this size, without depth. */
    static TextureTarget newResultTarget(String label, int width, int height) {
        return new TextureTarget(label, width, height, false, GpuFormat.RGBA8_UNORM);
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
