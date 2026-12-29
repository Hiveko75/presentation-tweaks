package io.github.hiveko.presentationtweaks.skyfade;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.GpuTextureView;

/**
 * The copy of the sky: a texture with the size and format of the game's main colour buffer, filled
 * once per frame right after the sky was drawn ({@link SkyCopy#copyFrom}) and read by Sodium's terrain shader.
 */
public final class SkyTexture {
    private SkyTexture() {}

    static TextureTarget create(int width, int height, GpuFormat wanted) {
        return new TextureTarget("Sky Fade sky copy", width, height, wanted, null);
    }

    static TextureTarget fallback() {
        return new TextureTarget("Sky Fade paused", 1, 1, GpuFormat.RGBA8_UNORM, null);
    }

    public static GpuTextureView view() {
        var sky = SkyCopy.current();
        return sky == null ? null : sky.getColorTextureView();
    }

    public static GpuTextureView paused() {
        var paused = SkyCopy.paused();
        return paused == null ? null : paused.getColorTextureView();
    }
}
