package io.github.hiveko.presentationtweaks.fxaa;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.renderer.GameRenderer;

/**
 * FXAA, what differs between Minecraft versions (1.21.11 to 26.4): the pass runs through the game's post chain and frame graph,
 * and its 8-bit result stands in for the main picture ({@link FxaaPostEffect}). The few places where these
 * versions name things differently are in {@code FxaaGame}, one per version. The mixins in {@code mixin.fxaa}
 * call in here; {@link Fxaa} decides whether the pass runs.
 */
public final class FxaaCompat {
    /** FXAA is there in this Minecraft version. */
    public static final boolean AVAILABLE = true;

    private static final FxaaPostEffect EFFECT = new FxaaPostEffect();

    private static boolean frameFinished;

    private FxaaCompat() {}

    /** Before a frame is drawn: the main target holds its own colour texture again. */
    public static void beginFrame() {
        frameFinished = false;
        EFFECT.beginFrame();
    }

    /** The frame is drawn, HUD included; what follows only shows it, or takes a screenshot of it. */
    public static void endFrame() {
        frameFinished = true;
    }

    /** Between two frames: whether the finished picture is the 8-bit one FXAA wrote and the HUD was drawn onto. */
    public static boolean finishedPictureIsEightBit() {
        return frameFinished && EFFECT.resultShown();
    }

    /** The target holding the world's actual colour texture, even while the menu shows the FXAA result. */
    public static RenderTarget colorOwner(RenderTarget main) {
        return EFFECT.colorOwner(main);
    }

    /** At the end of a resource load: see {@link FxaaPostEffect#preload}. */
    public static void preload(net.minecraft.client.Minecraft minecraft) {
        EFFECT.preload(minecraft);
    }

    public static void preloadBloom(net.minecraft.client.Minecraft minecraft) {
        EFFECT.preloadBloom(minecraft);
    }

    /** After the world is drawn and before the HUD. */
    public static void afterWorld(GameRenderer renderer) {
        int level = Fxaa.levelToDraw();
        if (level == Fxaa.OFF && !EFFECT.bloomActive()) {
            EFFECT.releaseResources();
            return;
        }
        EFFECT.apply(renderer, level);
    }

    /** The HUD drawer asks whether this frame's FXAA pass has already applied this HUD element (the vignette). */
    public static boolean tookVignette(Object element) {
        return EFFECT.tookVignette(element);
    }

    /** Before any render target destroys its textures. */
    public static void beforeDestroy(RenderTarget target) {
        EFFECT.beforeTargetDestroyed(target);
    }

    /** The game's renderer closes. */
    public static void close() {
        EFFECT.releaseResources();
    }

    /** A setting changed: a pass that failed while drawing is tried again. */
    public static void retry() {
        EFFECT.retry();
    }

    /** The resources were loaded again: also a chain that did not load is tried again. */
    public static void reloaded() {
        EFFECT.reloaded();
    }
}
