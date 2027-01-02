package io.github.hiveko.presentationtweaks.fxaa;

import com.mojang.blaze3d.pipeline.RenderTarget;
import io.github.hiveko.presentationtweaks.halo.HaloGame;
import io.github.hiveko.presentationtweaks.halo.SkyHalo;
import net.minecraft.client.Minecraft;

/**
 * FXAA, what differs between Minecraft versions (1.21.1): this version draws with OpenGL directly and has no post
 * chain a mod can add a target of its own to, so the pass is drawn here ({@link FxaaPass}). The mixins in
 * {@code mixin.fxaa} call in here; {@link Fxaa} decides whether the pass runs. In a frame the bloom marked, its last
 * pass does the FXAA as well ({@link BloomPass}), and it runs also with FXAA off. Either pass adds the sun and moon
 * halo ({@link SkyHalo}); with FXAA off the plain one runs for the halo alone.
 */
public final class FxaaCompat {
    private static final FxaaPass PASS = new FxaaPass();
    private static final BloomPass BLOOM = new BloomPass();
    private static boolean worldDrawn;

    private FxaaCompat() {}

    /** Before a frame is drawn. */
    public static void beginFrame() {
        worldDrawn = false;
        BLOOM.beginFrame();
    }

    /** The game draws the world in this frame. */
    public static void worldDrawn() {
        worldDrawn = true;
    }

    /** After the world is drawn and before the HUD. */
    public static void afterWorld() {
        int level = Fxaa.levelToDraw();
        Minecraft mc = Minecraft.getInstance();
        float[] halo = worldDrawn && SkyHalo.wanted() ? SkyHalo.frame(HaloGame.sky(mc), mc) : new float[0];
        PASS.useHalo(halo);
        if (worldDrawn && BLOOM.active() && BLOOM.draw(PASS, level)) return;
        BLOOM.finish();
        if (level == Fxaa.OFF && halo.length == 0) {
            if (!SkyHalo.wanted()) PASS.releasePicture();
            return;
        }
        if (worldDrawn) PASS.draw(level);
    }

    /** Before any render target destroys its textures. */
    public static void beforeDestroy(RenderTarget target) {
        PASS.beforeTargetDestroyed(target);
        BLOOM.beforeTargetDestroyed(target);
    }

    /** The game's renderer closes. */
    public static void close() {
        PASS.close();
        BLOOM.close();
    }

    /** The setting changed: the shader is loaded anew, also after a failure. */
    public static void retry() {
        PASS.retry();
        BLOOM.retry();
    }

    /** The resources were loaded again: every shader is loaded anew, also after a failure. */
    public static void reloaded() {
        PASS.retry();
        BLOOM.reloaded();
    }
}
