package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.textures.GpuTexture;
import java.util.Locale;

/**
 * The world's high-precision picture on Minecraft 26.2.
 *
 * <p>With Vulkan the picture's own format says it. With OpenGL cbbg leaves the format's name at eight bits and only
 * gives the driver a bigger one, so there the driver is asked ({@link GlPrecision}). The game compares the format a
 * pipeline names with the name the picture has, so the marking pipelines carry that name ({@code token}).</p>
 */
public record WorldFormat(GpuFormat token, boolean gl) {
    /** The format of this picture, or null if it is not a high-precision one. */
    public static WorldFormat of(RenderTarget target) {
        GpuTexture texture = target == null ? null : target.getColorTexture();
        if (texture == null) return null;
        GpuFormat format = texture.getFormat();
        if (format == GpuFormat.RGBA16_FLOAT || format == GpuFormat.RGBA32_FLOAT) return new WorldFormat(format, false);
        return GlPrecision.high(texture) ? new WorldFormat(format, true) : null;
    }

    /** One of the glow's own small pictures: half-float, no depth. */
    public TextureTarget glowTarget(String label, int width, int height) {
        return gl ? GlPrecision.halfFloat(() -> new TextureTarget(label, width, height, false, GpuFormat.RGBA8_UNORM))
                : new TextureTarget(label, width, height, false, GpuFormat.RGBA16_FLOAT);
    }

    /** 0 or 1: the place of this format in a list of two. */
    int index() { return token == GpuFormat.RGBA32_FLOAT ? 1 : 0; }

    String suffix() { return "_" + token.name().toLowerCase(Locale.ROOT); }
}
