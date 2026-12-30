package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.textures.GpuTexture;
import java.lang.ref.WeakReference;
import java.util.function.Supplier;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * High-precision pictures with OpenGL on Minecraft 1.21.11 to 26.2. The game has no name for such a format there.
 * cbbg makes the main picture with the ordinary name and gives the driver a half-float or float format, so only the
 * driver knows. The glow's own small pictures are made the same way. Render thread only.
 */
public final class GlPrecision {
    private static final GlPrecision CACHE = new GlPrecision();
    private WeakReference<GpuTexture> asked = new WeakReference<>(null);
    private boolean answer = false;
    private static boolean halfFloat = false;

    private GlPrecision() {}

    /** Whether the driver keeps this picture in 16 or 32 bits a channel, as float. Asked once per picture. */
    static boolean high(GpuTexture texture) {
        return CACHE.query(texture);
    }

    private boolean query(GpuTexture texture) {
        if (texture == asked.get()) return answer;
        if (!(texture instanceof GlTexture picture) || picture.isClosed()) return false;
        // around the game's own record of what is bound, and put back
        int before = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, picture.glId());
        int format = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_INTERNAL_FORMAT);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, before);
        asked = new WeakReference<>(texture);
        answer = format == GL30.GL_RGBA16F || format == GL30.GL_RGBA32F;
        return answer;
    }

    /** Makes a picture whose colour the driver keeps as half-float ({@code BloomGlFormatMixin}). */
    static <T> T halfFloat(Supplier<T> make) {
        halfFloat = true;
        try {
            return make.get();
        } finally {
            halfFloat = false;
        }
    }

    /** The driver's format for a picture that is being made. */
    public static int internalFormat(int original) {
        return halfFloat ? GL30.GL_RGBA16F : original;
    }
}
