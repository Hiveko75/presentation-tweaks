package io.github.hiveko.presentationtweaks.fxaa;

import java.util.List;

import io.github.hiveko.presentationtweaks.mixin.fxaa.PostChainAccessor;
import io.github.hiveko.presentationtweaks.mixin.fxaa.PostPassAccessor;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Moves the game's vignette from the HUD into the FXAA pass, so that it is applied before the picture is
 * rounded to 8 bits.
 * <p>
 * The game counts the vignette as the first HUD element: one full-screen picture that multiplies what is already
 * there (the game's vignette pipeline). The HUD is drawn after FXAA, onto the
 * rounded result, and a second rounding without noise turned the vignette's smooth darkening into visible bands,
 * most of all on dark, flat surfaces.
 * <p>
 * How it is taken over: by the time FXAA runs, the HUD for this frame is already collected. If it holds exactly one
 * vignette picture that covers the whole screen, the FXAA shader gets that picture's own texture and colour and
 * multiplies the scene with it before rounding, and the game's HUD drawer leaves that one element out
 * ({@code FxaaGuiRendererMixin}). The Vignette setting, the resource pack's texture, the brightness and the world
 * border's red tint are the game's own, since they are read from the element the game made. Anything else (no
 * vignette, two of them, one that another mod placed differently or drew something before, a fxaa.json without the
 * vignette entries, FXAA off or failed) is left to the game as before.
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
    private Object taken;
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
    void prepare(PostChain chain, GameRenderer renderer) {
        taken = null;
        shown = null;
        for (PostPass pass : ((PostChainAccessor) chain).presentationTweaks$passes()) {
            PostPassAccessor access = (PostPassAccessor) pass;
            var uniforms = access.presentationTweaks$customUniforms();
            if (!uniforms.containsKey(UNIFORM)) continue;
            VignetteInput input = input(access.presentationTweaks$inputs());
            if (input == null) continue;
            HudVignette vignette = FxaaGame.fullScreenVignette(renderer);
            if (vignette == null) {
                FxaaUniforms.write(uniforms, UNIFORM, 0.0F, 0.0F, 0.0F, 0.0F);
                return;
            }
            input.show(vignette.texture(), vignette.linear());
            int color = vignette.color();
            FxaaUniforms.write(uniforms, UNIFORM, (color >> 16 & 0xFF) / 255.0F, (color >> 8 & 0xFF) / 255.0F,
                    (color & 0xFF) / 255.0F, (color >>> 24) / 255.0F);
            shown = input;
            taken = vignette.element();
            if (!announced) {
                announced = true;
                LOGGER.info("The vignette is applied in the FXAA pass, before the picture is rounded to 8 bits");
            }
            return;
        }
    }

    /**
     * For a chain that turned out not to write the mod's result (a resource pack's own fxaa.json), called before it is
     * drawn: the game's HUD goes on drawing the vignette then, so the chain must not apply it as well.
     */
    void giveBack(PostChain chain) {
        if (taken == null) return;
        for (PostPass pass : ((PostChainAccessor) chain).presentationTweaks$passes()) {
            FxaaUniforms.write(((PostPassAccessor) pass).presentationTweaks$customUniforms(), UNIFORM,
                    0.0F, 0.0F, 0.0F, 0.0F);
        }
        finish(false);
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
}
