package io.github.hiveko.presentationtweaks.skyfade;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.shaders.FogShape;
import com.mojang.blaze3d.systems.RenderSystem;
import io.github.hiveko.presentationtweaks.skyfade.config.SkyFadeConfig;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;

/**
 * The picture of the clouds for the smooth way of showing clouds through the fade (Minecraft 1.21.1).
 *
 * <p>The game draws the clouds after the terrain, so the terrain shader cannot know what cloud lies behind a
 * pixel. Here the game's own cloud drawing is run once more, before the terrain, into a colour and depth texture
 * of the size of the main picture ({@link #draw}). The terrain shader reads both and makes the clouds behind a
 * fading pixel part of what it fades into (ShaderPatch.oneFogThrough). It is the game's own drawing with the
 * game's cloud shader, so resource packs that change the clouds and mods that change their colour or shape apply to
 * the picture as well.
 *
 * <p>The picture is only drawn while the game itself draws its clouds: the game's cloud drawing is watched
 * ({@link #gameDrew}), and without it in the last second nothing is drawn here. So when another mod draws the
 * clouds in its own way, or the clouds are off, there is no picture, a 1x1 texture is bound instead and the
 * shader uses the pattern. The same happens if drawing fails once (logged).
 */
public final class CloudTexture {
    private static final long RECENT_NANOS = 1_000_000_000L;

    private static TextureTarget target;
    /** True from the moment this frame's clouds were drawn until the next frame starts its terrain. */
    private static boolean drawn;
    private static boolean drawing;
    private static long gameDrewAt;
    private static boolean failed;

    private CloudTexture() {}

    /** Called once per frame before the terrain is drawn: the picture of the frame before no longer counts. */
    public static void newFrame() {
        drawn = false;
    }

    /**
     * Called at the draw call of the game's clouds, which Sodium replaces with its own on this version (not for the
     * drawing made here).
     */
    public static void gameDrew() {
        if (!drawing) gameDrewAt = System.nanoTime();
    }

    /** True when the smooth way is switched on, the fade is drawing and the game drew its clouds a moment ago. */
    private static boolean wanted() {
        return !failed && SkyFadeConfig.cloudsSmoothActive() && SkyFade.skyReady()
                && gameDrewAt != 0 && System.nanoTime() - gameDrewAt <= RECENT_NANOS;
    }

    /**
     * Draws this frame's clouds into the picture. To be called after the sky, when the fog for the terrain is set.
     *
     * @param clouds draws the game's clouds of this frame; it gets the picture, which is already bound, for the
     *               transparency setting Fabulous, where the clouds pick what they draw on themselves
     */
    public static void draw(RenderTarget main, Consumer<RenderTarget> clouds) {
        if (main == null || !wanted()) return;
        float fogStart = RenderSystem.getShaderFogStart();
        float fogEnd = RenderSystem.getShaderFogEnd();
        FogShape fogShape = RenderSystem.getShaderFogShape();
        float[] fogColor = RenderSystem.getShaderFogColor().clone();
        try {
            if (!ensure(main.width, main.height)) return;
            // depth and colour can only be cleared while they can be written
            RenderSystem.depthMask(true);
            RenderSystem.colorMask(true, true, true, true);
            target.clear(Minecraft.ON_OSX);
            target.bindWrite(true);
            drawing = true;
            try {
                clouds.accept(target);
            } finally {
                drawing = false;
            }
            drawn = true;
        } catch (RuntimeException e) {
            fail(e);
        } finally {
            main.bindWrite(true);
            RenderSystem.setShaderFogStart(fogStart);
            RenderSystem.setShaderFogEnd(fogEnd);
            RenderSystem.setShaderFogShape(fogShape);
            RenderSystem.setShaderFogColor(fogColor[0], fogColor[1], fogColor[2], fogColor[3]);
        }
    }

    /** Switches the cloud picture off for this session after an error (logged once); the shader then uses the pattern. */
    private static void fail(RuntimeException e) {
        drawn = false;
        if (!failed) {
            failed = true;
            SkyFade.LOGGER.error("Could not draw the clouds for Sky Fade's smooth cloud fade; the pattern is used instead", e);
        }
    }

    /** The OpenGL texture with the cloud colours of this frame (colour times alpha, alpha), or 0 when there is no picture. */
    public static int colorId() {
        return drawn && target != null ? Math.max(0, target.getColorTextureId()) : 0;
    }

    /** The OpenGL texture with the cloud depth of this frame, or 0 when there is no picture. */
    public static int depthId() {
        return drawn && target != null ? Math.max(0, target.getDepthTextureId()) : 0;
    }

    private static boolean ensure(int width, int height) {
        if (width <= 1 || height <= 1) return false;
        if (target != null && (target.width != width || target.height != height)) {
            target.destroyBuffers();
            target = null;
        }
        if (target == null) {
            target = new TextureTarget(width, height, true, Minecraft.ON_OSX);
            target.setClearColor(0f, 0f, 0f, 0f);
        }
        return true;
    }
}
