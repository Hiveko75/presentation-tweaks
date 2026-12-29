package io.github.hiveko.presentationtweaks.skyfade;

import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;

/**
 * The picture of the clouds for the smooth way of showing clouds through the fade (Minecraft 1.21.11 and 26.1.2).
 *
 * <p>The game draws the clouds after the terrain, so the terrain shader cannot know what cloud lies behind a
 * pixel. Here the game's own cloud renderer is run once more, before the terrain, into a colour and depth texture
 * of the size of the main picture ({@link CloudPass#draw}). The terrain shader reads both and makes the clouds behind a
 * fading pixel part of what it fades into (ShaderPatch.withClouds). It is the game's own drawing with the
 * game's cloud shader, so resource packs that change the clouds and mods that change their colour or shape apply to
 * the picture as well.
 *
 * <p>The picture is only drawn while the game itself draws its clouds: the game's cloud drawing is watched
 * ({@link CloudTarget}), and without it in the last second nothing is drawn here. So when another mod draws the
 * clouds in its own way, or the clouds are off, there is no picture, a 1x1 texture is bound instead and the
 * shader uses the pattern. The same happens if drawing fails once (logged).
 */
public final class CloudTexture {
    private static TextureTarget target;

    private CloudTexture() {}

    static void copySky(RenderTarget target) {
        if (target.getColorTexture() instanceof GlTexture color) {
            SkyGl.copyFromTexture(color.glId(), target.width, target.height);
        }
    }

    static TextureTarget prepare(RenderTarget main) {
        if (!ensure(main.width, main.height)) return null;
        // this version's depth grows away from the camera: empty is 1
        RenderSystem.getDevice().createCommandEncoder()
                .clearColorAndDepthTextures(target.getColorTexture(), 0, target.getDepthTexture(), 1.0);
        return target;
    }

    /** The OpenGL texture with the cloud colours of this frame (colour times alpha, alpha), or 0 when there is no picture. */
    public static int colorId() {
        return CloudPass.drawn() && target != null ? id(target.getColorTexture()) : 0;
    }

    /** The OpenGL texture with the cloud depth of this frame, or 0 when there is no picture. */
    public static int depthId() {
        return CloudPass.drawn() && target != null ? id(target.getDepthTexture()) : 0;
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
