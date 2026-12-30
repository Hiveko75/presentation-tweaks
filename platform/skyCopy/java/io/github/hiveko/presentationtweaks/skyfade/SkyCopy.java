package io.github.hiveko.presentationtweaks.skyfade;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.pipeline.RenderTarget;

/** Owns the pre-terrain copy across frames. Recreate it when size or pixel format changes. */
public final class SkyCopy {
    // One owner for both render-thread textures. Allocate GPU storage only on first use.
    private static final SkyCopy SKY = new SkyCopy();

    private TextureTarget target;
    private boolean filled;
    private TextureTarget pausedTarget;
    private boolean failed;

    private SkyCopy() {}

    public static void copyFrom(RenderTarget main) {
        SKY.copy(main);
    }

    private void copy(RenderTarget main) {
        var source = main.getColorTexture();
        if (source == null || source.isClosed()) return;
        try {
            int width = source.getWidth(0);
            int height = source.getHeight(0);
            if (width <= 0 || height <= 0) return;
            if (target != null && (target.width != width || target.height != height
                    || target.getColorTexture() == null || target.getColorTexture().getFormat() != source.getFormat())) {
                target.destroyBuffers();
                target = null;
            }
            if (target == null) {
                filled = false;
                target = SkyTexture.create(width, height, source.getFormat());
            }
            var sky = target.getColorTexture();
            if (sky == null) return;
            RenderSystem.getDevice().createCommandEncoder()
                    .copyTextureToTexture(source, sky, 0, 0, 0, 0, 0, source.getWidth(0), source.getHeight(0));
            filled = true;
            SkyFade.skyCopied();
        } catch (RuntimeException e) {
            fail(e);
        }
    }

    /** The sky texture for the terrain shader, or null if the sky has not been copied yet. */
    static TextureTarget current() {
        return SKY.filled ? SKY.target : null;
    }

    static TextureTarget paused() {
        return SKY.fallback();
    }

    private TextureTarget fallback() {
        if (pausedTarget == null) {
            try {
                pausedTarget = SkyTexture.fallback();
            } catch (RuntimeException e) {
                fail(e);
            }
        }
        return pausedTarget;
    }

    private void fail(RuntimeException e) {
        if (!failed) {
            failed = true;
            SkyFade.LOGGER.error("Could not copy the sky for Sky Fade; the edge of the world may show a wrong colour", e);
        }
    }
}
