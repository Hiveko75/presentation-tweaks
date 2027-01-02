package io.github.hiveko.presentationtweaks.fxaa;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import io.github.hiveko.presentationtweaks.mixin.fxaa.GameRendererHudAccessor;
import io.github.hiveko.presentationtweaks.halo.HaloSky;
import io.github.hiveko.presentationtweaks.halo.SkyHalo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.state.BlitRenderState;
import net.minecraft.client.gui.render.state.GuiRenderState;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.material.FogType;

/**
 * What {@link FxaaPostEffect} and {@link FxaaVignette} need from the game and Minecraft 1.21.11 names in its own way.
 */
public final class FxaaGame extends FxaaFrame {
    public static final String BEFORE_HUD = "Lnet/minecraft/client/gui/render/GuiRenderer;render(Lcom/mojang/blaze3d/buffers/GpuBufferSlice;)V";

    private FxaaGame() {}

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

    /** What the sun and moon halo needs of this frame's sky, or null where the game draws no sun and no moon. */
    static HaloSky haloSky(GameRenderer renderer) {
        var sky = renderer.getLevelRenderState().skyRenderState;
        var camera = renderer.getMainCamera();
        if (camera.getFluidInCamera() != FogType.NONE || sky.skybox != DimensionType.Skybox.OVERWORLD
                || sky.moonPhase == null) return null;
        return new HaloSky(sky.sunAngle, sky.moonAngle, sky.rainBrightness, SkyHalo.litPart(sky.moonPhase.index()),
                camera.rotation(), camera.position());
    }
}
