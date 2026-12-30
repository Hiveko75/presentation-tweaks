package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.TextureFormat;

/**
 * The world's high-precision picture on Minecraft 1.21.11 and 26.1, which draw with OpenGL only. The game has no name
 * for such a format there: cbbg leaves the name at eight bits and gives the driver a bigger one, so the driver is
 * asked ({@link GlPrecision}). {@code token} is the name.
 */
public record WorldFormat(TextureFormat token) {
    /** The format of this picture, or null if it is not a high-precision one. */
    public static WorldFormat of(RenderTarget target) {
        GpuTexture texture = target == null ? null : target.getColorTexture();
        return texture != null && GlPrecision.high(texture) ? new WorldFormat(texture.getFormat()) : null;
    }

    /** One of the glow's own small pictures: half-float, no depth. */
    public TextureTarget glowTarget(String label, int width, int height) {
        return GlPrecision.halfFloat(() -> new TextureTarget(label, width, height, false));
    }

    /** The place of this format in a list of two; there is only one here. */
    int index() { return 0; }

    /** Nothing to tell apart in a pipeline's name. */
    String suffix() { return ""; }
}
