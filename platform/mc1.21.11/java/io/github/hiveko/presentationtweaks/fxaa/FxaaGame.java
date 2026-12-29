package io.github.hiveko.presentationtweaks.fxaa;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import io.github.hiveko.presentationtweaks.mixin.fxaa.GameRendererHudAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.state.BlitRenderState;
import net.minecraft.client.gui.render.state.GuiRenderState;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderPipelines;

/**
 * What {@link FxaaPostEffect} and {@link FxaaVignette} need from the game and Minecraft 1.21.11 names in its own way.
 */
public final class FxaaGame {
    public static final String BEFORE_HUD = "Lnet/minecraft/client/gui/render/GuiRenderer;render(Lcom/mojang/blaze3d/buffers/GpuBufferSlice;)V";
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
        return Minecraft.getInstance().getMainRenderTarget();
    }

    /** An 8-bit picture of this size, without depth. */
    static TextureTarget newResultTarget(String label, int width, int height) {
        return new TextureTarget(label, width, height, false);
    }

    /**
     * The one vignette picture of this frame's HUD if it is drawn the way the game draws it, otherwise null. The game
     * draws it before everything else. When another mod has put an element before it, that element has to be darkened
     * by it too, which the FXAA pass cannot do: then the game draws the vignette itself.
     */
    static BlitRenderState firstVignette(GameRenderer renderer) {
        GuiRenderState hud = ((GameRendererHudAccessor) renderer).presentationTweaks$guiRenderState();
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
