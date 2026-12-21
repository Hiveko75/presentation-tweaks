package io.github.hiveko.presentationtweaks.fxaa;

import java.util.List;
import java.util.Map;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import io.github.hiveko.presentationtweaks.mixin.fxaa.PostChainAccessor;
import io.github.hiveko.presentationtweaks.mixin.fxaa.PostPassAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.client.renderer.state.gui.BlitRenderState;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.joml.Matrix3x2fc;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Moves the game's vignette from the HUD into the FXAA pass (26.4), so that it is applied before the picture is
 * rounded to 8 bits.
 * <p>
 * The game counts the vignette as the first HUD element: one full-screen picture that multiplies what is already
 * there ({@code GuiPipeline.VIGNETTE}, drawn from {@code Hud.extractVignette}). The HUD is drawn after FXAA, onto the
 * rounded result, and a second rounding without noise turned the vignette's smooth darkening into visible bands,
 * most of all on dark, flat surfaces.
 * <p>
 * How it is taken over: by the time FXAA runs, the HUD for this frame is already collected. If it holds exactly one
 * vignette picture that covers the whole screen, the FXAA shader gets that picture's own texture and colour and
 * multiplies the scene with it before rounding, and the game's HUD drawer leaves that one element out
 * ({@code FxaaGuiRendererMixin}). The Vignette setting, the resource pack's texture, the brightness and the world
 * border's red tint are the game's own, since they are read from the element the game made. Anything else (no
 * vignette, two of them, one that another mod placed differently, a fxaa.json without the vignette entries, FXAA off
 * or failed) is left to the game as before.
 * <p>
 * Reading the collected HUD, not the place where the game collects it, also keeps this independent of mods that
 * collect the HUD less often than every frame (Gnetum hands the vignette on every frame, read in 4.7.0).
 */
final class FxaaVignette {
    /** The value block of fxaa.json with the vignette's colour; all zero while no vignette is taken over. */
    private static final String UNIFORM = "FxaaVignette";
    /** The texture entry of fxaa.json; the shader knows it as {@code VignetteSampler}. */
    private static final String SAMPLER = "Vignette";
    private static final Logger LOGGER = LoggerFactory.getLogger("Presentation Tweaks");

    private VignetteInput shown;
    private GuiElementRenderState taken;
    private boolean announced;

    /** Before a frame is drawn. */
    void beginFrame() {
        taken = null;
    }

    /** The HUD drawer asks: was this element already applied by this frame's FXAA pass? */
    boolean took(Object element) {
        return element != null && element == taken;
    }

    /**
     * Before this frame's FXAA pass is added: hands the vignette to the pass if there is one to take, and tells the
     * shader that there is none otherwise.
     */
    void prepare(PostChain chain, GuiRenderState hud) {
        taken = null;
        shown = null;
        for (PostPass pass : ((PostChainAccessor) chain).presentationTweaks$passes()) {
            PostPassAccessor access = (PostPassAccessor) pass;
            Map<String, GpuBuffer> uniforms = access.presentationTweaks$customUniforms();
            if (!uniforms.containsKey(UNIFORM)) continue;
            VignetteInput input = input(access.presentationTweaks$inputs());
            if (input == null) continue;
            BlitRenderState vignette = fullScreenVignette(hud);
            if (vignette == null) {
                FxaaUniforms.write(uniforms, UNIFORM, 0.0F, 0.0F, 0.0F, 0.0F);
                return;
            }
            TextureSetup textures = vignette.textureSetup();
            GpuSampler sampler = textures.sampler0();
            input.show(textures.texure0(), sampler == null || sampler.getMagFilter() == FilterMode.LINEAR);
            int color = vignette.color();
            FxaaUniforms.write(uniforms, UNIFORM, (color >> 16 & 0xFF) / 255.0F, (color >> 8 & 0xFF) / 255.0F,
                    (color & 0xFF) / 255.0F, (color >>> 24) / 255.0F);
            shown = input;
            taken = vignette;
            if (!announced) {
                announced = true;
                LOGGER.info("The vignette is applied in the FXAA pass, before the picture is rounded to 8 bits");
            }
            return;
        }
    }

    /** After the pass was drawn, or was not: the texture is let go, and a pass that failed gives the vignette back. */
    void finish(boolean drawn) {
        if (shown != null) shown.clear();
        shown = null;
        if (!drawn) taken = null;
    }

    /** The pass's vignette texture entry, put in the place of the entry the game made from fxaa.json. */
    private static VignetteInput input(List<PostPass.Input> inputs) {
        for (int i = 0; i < inputs.size(); i++) {
            PostPass.Input input = inputs.get(i);
            if (!SAMPLER.equals(input.samplerName())) continue;
            if (input instanceof VignetteInput mine) return mine;
            VignetteInput mine = new VignetteInput(input);
            inputs.set(i, mine);
            return mine;
        }
        return null;
    }

    /** The one vignette picture of this frame's HUD, if it is drawn the way the game draws it. */
    private static BlitRenderState fullScreenVignette(GuiRenderState hud) {
        BlitRenderState[] found = new BlitRenderState[1];
        int[] count = new int[1];
        hud.forEachElement(element -> {
            if (element instanceof BlitRenderState blit && blit.pipeline() == GuiPipeline.VIGNETTE) {
                found[0] = blit;
                count[0]++;
            }
        }, GuiRenderState.TraverseRange.ALL);
        BlitRenderState blit = found[0];
        if (count[0] != 1 || blit == null) return null;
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
        return blit;
    }
}
