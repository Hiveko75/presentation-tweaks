package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.systems.RenderSystem;
import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import java.io.IOException;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

/** Bloom: the shader the sun and the moon are drawn with on Minecraft 1.21.1 in a marked frame. */
public final class BloomSky {
    private BloomSky() {}

    /**
     * The marking shader, or null for the game's own. Only for the draw this shader was written for: the game's
     * shader, and the blend that replaces the picture's alpha with the drawn one. Anything else (another mod's sun)
     * is drawn as it is.
     */
    public static ShaderInstance shader(CelestialMark body) {
        if (body == CelestialMark.NONE || !BloomPass.marking() || BloomPass.skyFailure() || !BloomSettings.sunAndMoon()
                || RenderSystem.getShader() == null || RenderSystem.getShader() != GameRenderer.getPositionTexShader()
                || !GL11.glIsEnabled(GL11.GL_BLEND)
                || GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB) != GL11.GL_SRC_ALPHA
                || GL11.glGetInteger(GL14.GL_BLEND_DST_RGB) != GL11.GL_ONE
                || GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA) != GL11.GL_ONE
                || GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA) != GL11.GL_ZERO) return null;
        try {
            return body == CelestialMark.SUN ? BloomShaders.sky("bloom_sun", "PT_SUN") : BloomShaders.sky("bloom_moon");
        } catch (IOException | RuntimeException failure) {
            BloomPass.skyFailed(failure);
            return null;
        }
    }
}
