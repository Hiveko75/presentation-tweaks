package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import io.github.hiveko.presentationtweaks.fxaa.FxaaCompat;
import io.github.hiveko.presentationtweaks.mixin.bloom.BloomPostPassAccessor;
import java.lang.reflect.Method;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.client.renderer.RenderPipelines;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 26.3 binds a format-specific pipeline. Only CBBG owns the post-pass variant cache. */
public final class BloomPreload {
    private static final Logger LOG = LoggerFactory.getLogger("Presentation Tweaks");
    private BloomPreload() {}

    private static GpuTextureView worldView(Minecraft mc) {
        var world = FxaaCompat.colorOwner(mc.gameRenderer.mainRenderTarget());
        return world == null ? null : world.getColorTextureView();
    }

    static void sky(Minecraft mc) {
        var view = worldView(mc);
        if (view == null) return;
        var format = view.texture().getFormat();
        var base = RenderPipelines.CELESTIAL;
        var variant = BloomSkyPipeline.variant(base, format);
        if (variant == base) return;
        boolean ready = RenderSystem.getCompiledPipelineNullable(variant) != null;
        // The sun has a variant of its own (a larger halo); the one above is the moon's.
        var sun = BloomSkyPipeline.variant(base, format, true);
        boolean sunReady = sun != base && RenderSystem.getCompiledPipelineNullable(sun) != null;
        LOG.info("Bloom sun and moon preload ready={} sun={} format={}", ready, sunReady, format);
    }

    public static int post(Minecraft mc, List<PostPass> passes) {
        var view = worldView(mc);
        if (view == null || view.texture().getFormat() != GpuFormat.RGBA16_FLOAT) return 0;
        Method warm;
        try {
            warm = Class.forName("io.github.hiveko.vanillafinest.fixes.performance.ResourcePreload")
                    .getMethod("warmPost16", RenderPipeline.class, GpuTextureView.class);
        } catch (ClassNotFoundException | NoSuchMethodException unavailable) {
            return 0;
        }
        int ready = 0;
        for (PostPass pass : passes) {
            try {
                var pipeline = ((BloomPostPassAccessor) pass).presentationTweaks$bloomPipeline();
                if (Boolean.TRUE.equals(warm.invoke(null, pipeline, view))) ready++;
            } catch (ReflectiveOperationException | LinkageError | RuntimeException failure) {
                LOG.warn("Skipping optional bloom pipeline", failure);
            }
        }
        return ready;
    }
}
