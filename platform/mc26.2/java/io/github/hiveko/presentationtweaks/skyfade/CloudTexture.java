package io.github.hiveko.presentationtweaks.skyfade;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import org.joml.Vector4f;
import org.joml.Vector4fc;

/**
 * The picture of the clouds for the smooth way of showing clouds through the fade (Minecraft 26.2).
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
    private static final Vector4fc EMPTY = new Vector4f(0f, 0f, 0f, 0f);

    // The target and its format belong to the same render-thread capture.
    private static final CloudTexture CLOUDS = new CloudTexture();

    private TextureTarget target;
    private GpuFormat format;

    private CloudTexture() {}

    static void copySky(RenderTarget target) {
        SkyCopy.copyFrom(target);
    }

    static TextureTarget prepare(RenderTarget main) {
        return CLOUDS.clear(main);
    }

    private TextureTarget clear(RenderTarget main) {
        GpuTexture color = main.getColorTexture();
        if (color == null || color.isClosed()) return null;
        if (!ensure(color.getWidth(0), color.getHeight(0), color.getFormat())) return null;
        // this version's depth grows towards the camera: empty is 0
        RenderSystem.getDevice().createCommandEncoder()
                .clearColorAndDepthTextures(target.getColorTexture(), EMPTY, target.getDepthTexture(), 0.0);
        return target;
    }

    /** The cloud colours of this frame (colour times alpha, alpha), or null when there is no picture. */
    public static GpuTextureView color() {
        return CloudPass.drawn() && CLOUDS.target != null ? CLOUDS.target.getColorTextureView() : null;
    }

    /** The cloud depth of this frame, or null when there is no picture. */
    public static GpuTextureView depth() {
        return CloudPass.drawn() && CLOUDS.target != null ? CLOUDS.target.getDepthTextureView() : null;
    }

    private boolean ensure(int width, int height, GpuFormat wanted) {
        if (width <= 1 || height <= 1) return false;
        if (target != null && (target.width != width || target.height != height || format != wanted)) {
            target.destroyBuffers();
            target = null;
        }
        if (target == null) {
            target = new TextureTarget("Sky Fade clouds", width, height, true, wanted);
            format = wanted;
        }
        return target.getColorTexture() != null && target.getDepthTexture() != null;
    }
}
