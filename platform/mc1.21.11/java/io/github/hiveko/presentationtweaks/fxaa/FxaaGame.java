package io.github.hiveko.presentationtweaks.fxaa;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTextureView;
import io.github.hiveko.presentationtweaks.mixin.fxaa.GameRendererHudAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.state.BlitRenderState;
import net.minecraft.client.gui.render.state.GuiRenderState;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderPipelines;
import org.joml.Matrix3x2fc;

/**
 * What {@link FxaaPostEffect} and {@link FxaaVignette} need from the game and Minecraft 1.21.11 names in its own way.
 */
public final class FxaaGame {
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
    static HudVignette fullScreenVignette(GameRenderer renderer) {
        GuiRenderState hud = ((GameRendererHudAccessor) renderer).presentationTweaks$guiRenderState();
        BlitRenderState[] found = new BlitRenderState[1];
        int[] count = new int[1];
        boolean[] first = new boolean[1];
        boolean[] any = new boolean[1];
        hud.forEachElement(element -> {
            if (element instanceof BlitRenderState blit && blit.pipeline() == RenderPipelines.VIGNETTE) {
                found[0] = blit;
                count[0]++;
                if (!any[0]) first[0] = true;
            }
            any[0] = true;
        }, GuiRenderState.TraverseRange.ALL);
        BlitRenderState blit = found[0];
        if (count[0] != 1 || blit == null || !first[0]) return null;
        GpuTextureView texture = blit.textureSetup().texure0();
        if (texture == null || texture.isClosed() || blit.scissorArea() != null) return null;
        var window = Minecraft.getInstance().getWindow();
        if (blit.x0() != 0 || blit.y0() != 0 || blit.x1() != window.getGuiScaledWidth()
                || blit.y1() != window.getGuiScaledHeight()) {
            return null;
        }
        if (blit.u0() != 0.0F || blit.u1() != 1.0F || blit.v0() != 0.0F || blit.v1() != 1.0F) return null;
        Matrix3x2fc pose = blit.pose();
        if (pose.m00() != 1.0F || pose.m01() != 0.0F || pose.m10() != 0.0F || pose.m11() != 1.0F
                || pose.m20() != 0.0F || pose.m21() != 0.0F) {
            return null;
        }
        GpuSampler sampler = blit.textureSetup().sampler0();
        return new HudVignette(blit, texture, sampler == null || sampler.getMagFilter() == FilterMode.LINEAR, blit.color());
    }
}
