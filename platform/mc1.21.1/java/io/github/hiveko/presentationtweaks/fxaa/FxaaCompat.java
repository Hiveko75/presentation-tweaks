package io.github.hiveko.presentationtweaks.fxaa;

import com.mojang.blaze3d.pipeline.RenderTarget;

/**
 * FXAA, what differs between Minecraft versions (1.21.1): this version draws with OpenGL directly and has no post
 * chain a mod can add a target of its own to, so the pass is drawn here ({@link FxaaPass}). The mixins in
 * {@code mixin.fxaa} call in here; {@link Fxaa} decides whether the pass runs.
 */
public final class FxaaCompat {
    /** FXAA is there in this Minecraft version. */
    public static final boolean AVAILABLE = true;

    private static final FxaaPass PASS = new FxaaPass();
    private static boolean worldDrawn;

    private FxaaCompat() {}

    /** Before a frame is drawn. */
    public static void beginFrame() {
        worldDrawn = false;
    }

    /** The game draws the world in this frame. */
    public static void worldDrawn() {
        worldDrawn = true;
    }

    /** After the world is drawn and before the HUD. */
    public static void afterWorld() {
        int level = Fxaa.levelToDraw();
        if (level == Fxaa.OFF) {
            PASS.releasePicture();
            return;
        }
        if (worldDrawn) PASS.draw(level);
    }

    /** Before any render target destroys its textures. */
    public static void beforeDestroy(RenderTarget target) {
        PASS.beforeTargetDestroyed(target);
    }

    /** The game's renderer closes. */
    public static void close() {
        PASS.close();
    }

    /** The setting changed or the resources were loaded again: the shader is loaded anew, also after a failure. */
    public static void retry() {
        PASS.retry();
    }
}
