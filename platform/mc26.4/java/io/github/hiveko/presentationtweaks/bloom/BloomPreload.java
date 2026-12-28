package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import io.github.hiveko.presentationtweaks.mixin.bloom.BloomPostPassAccessor;
import io.github.hiveko.presentationtweaks.skyfade.TerrainFadePreload;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 26.4.1 caches the pipeline together with the subpass's index and layout compatibility key. */
public final class BloomPreload {
    private static final Logger LOG = LoggerFactory.getLogger("Presentation Tweaks");
    private static final boolean SUPPORTED = FabricLoader.getInstance().getModContainer("minecraft")
            .map(mod -> "26.4.1".equals(mod.getMetadata().getVersion().getFriendlyString())).orElse(false);
    private BloomPreload() {}

    static void sky(Minecraft mc) {
        if (!SUPPORTED) return;
        var base = RenderPipelines.sky(new RenderPipelines.SkyParameters(SkyRenderer.SkyElement.CELESTIAL));
        var variant = BloomSkyPipeline.variant(base);
        if (variant == base) return;
        // Improved Fog draws the sky separately. Otherwise it shares the world's depth attachment.
        boolean separate = mc.options.improvedFog().get();
        var layout = separate ? RenderPassLayouts.COLOR_ONLY : RenderPassLayouts.COLOR_DEPTH;
        boolean ready = TerrainFadePreload.warmFloat(variant, layout.subpass(0));
        // The sun has a variant of its own (a larger halo); the one above is the moon's.
        var sun = BloomSkyPipeline.variant(base, true);
        boolean sunReady = sun != base && TerrainFadePreload.warmFloat(sun, layout.subpass(0));
        LOG.info("Bloom sun and moon preload ready={} sun={} separateSky={}", ready, sunReady, separate);
    }

    public static int post(Minecraft mc, List<PostPass> passes) {
        if (!SUPPORTED) return 0;
        // All five glow pictures use this format regardless of the main picture. The layout is
        // equivalent to CBBG's float COLOR_ONLY. It describes one attachment and creates no texture.
        var color = RenderPassLayout.simple("PT Bloom", GpuFormat.RGBA16_FLOAT).subpass(0);
        int ready = 0;
        for (PostPass pass : passes) {
            try {
                var pipeline = ((BloomPostPassAccessor) pass).presentationTweaks$bloomPipeline();
                if (RenderSystem.getCompiledPipelineNullable(pipeline, color) != null) ready++;
            } catch (RuntimeException | LinkageError failure) {
                LOG.warn("Skipping optional bloom pipeline", failure);
            }
        }
        return ready;
    }
}
