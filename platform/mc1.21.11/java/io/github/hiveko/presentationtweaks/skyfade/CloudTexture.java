package io.github.hiveko.presentationtweaks.skyfade;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import io.github.hiveko.presentationtweaks.skyfade.config.SkyFadeConfig;

/**
 * The picture of the clouds for the smooth way of showing clouds through the fade (Minecraft 1.21.11).
 *
 * <p>The game draws the clouds after the terrain, so the terrain shader cannot know what cloud lies behind a
 * pixel. Here the game's own cloud renderer is run once more, before the terrain, into a colour and depth texture
 * of the size of the main picture ({@link #draw}). The terrain shader reads both and makes the clouds behind a
 * fading pixel part of what it fades into (ShaderPatch.withClouds). It is the game's own drawing with the
 * game's cloud shader, so resource packs that change the clouds and mods that change their colour or shape apply to
 * the picture as well.
 *
 * <p>The picture is only drawn while the game itself draws its clouds: the game's cloud drawing is watched
 * ({@link #target}), and without it in the last second nothing is drawn here. So when another mod draws the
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
     * Called where the game's cloud renderer picks what it draws on, right before its draw call: for the drawing made
     * here that is the picture. Otherwise the game is drawing its own clouds, which is noted, and nothing changes.
     */
    public static RenderTarget target(RenderTarget games) {
        if (drawing) return target;
        gameDrewAt = System.nanoTime();
        return games;
    }

    /** True when the smooth way is switched on, the fade is drawing and the game drew its clouds a moment ago. */
    private static boolean wanted() {
        return !failed && SkyFadeConfig.cloudsSmoothActive() && SkyFade.skyReady()
                && gameDrewAt != 0 && System.nanoTime() - gameDrewAt <= RECENT_NANOS;
    }

    /**
     * Draws this frame's clouds into the picture. To be called between the sky and the terrain, while no render pass
     * is open.
     *
     * @param fog    the fog the game draws the terrain and the clouds with
     * @param clouds the game's own call that draws this frame's clouds, or null when it draws none
     */
    public static void draw(RenderTarget main, GpuBufferSlice fog, Runnable clouds) {
        if (main == null || clouds == null || !wanted()) return;
        try {
            if (!ensure(main.width, main.height)) return;
            // this version's depth grows away from the camera: empty is 1
            RenderSystem.getDevice().createCommandEncoder()
                    .clearColorAndDepthTextures(target.getColorTexture(), 0, target.getDepthTexture(), 1.0);
            GpuBufferSlice fogBefore = RenderSystem.getShaderFog();
            RenderSystem.setShaderFog(fog);
            drawing = true;
            try {
                clouds.run();
            } finally {
                drawing = false;
                RenderSystem.setShaderFog(fogBefore);
            }
            drawn = true;
        } catch (RuntimeException e) {
            fail(e);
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
        return drawn && target != null ? id(target.getColorTexture()) : 0;
    }

    /** The OpenGL texture with the cloud depth of this frame, or 0 when there is no picture. */
    public static int depthId() {
        return drawn && target != null ? id(target.getDepthTexture()) : 0;
    }

    private static int id(GpuTexture texture) {
        return texture instanceof GlTexture gl && !gl.isClosed() ? gl.glId() : 0;
    }

    private static boolean ensure(int width, int height) {
        if (width <= 1 || height <= 1) return false;
        if (target != null && (target.width != width || target.height != height)) {
            target.destroyBuffers();
            target = null;
        }
        if (target == null) target = new TextureTarget("Sky Fade clouds", width, height, true);
        return target.getColorTexture() != null && target.getDepthTexture() != null;
    }
}
