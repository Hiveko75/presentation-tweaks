package io.github.hiveko.presentationtweaks.bloom;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.*;

import com.mojang.renderpearl.api.GpuFormat;
import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.mockito.MockedStatic;


record SkyAttachments(MockedStatic<BloomPass> pass) {
    static com.mojang.renderpearl.api.pipeline.RenderPipeline framePipeline(RenderType frame) {
        return frame.pipeline();
    }

    static com.mojang.renderpearl.api.pipeline.RenderPipeline particle(boolean glow) {
        return glow ? net.minecraft.client.renderer.RenderPipelines.TRANSLUCENT_PARTICLE
                : net.minecraft.client.renderer.RenderPipelines.OPAQUE_PARTICLE;
    }

    static com.mojang.renderpearl.api.pipeline.RenderPipeline celestial(boolean sun) {
        return BloomSkyPipeline.variant(net.minecraft.client.renderer.RenderPipelines.CELESTIAL,
                GpuFormat.RGBA16_FLOAT, sun);
    }

    Object select(BloomItemPipeline base, boolean sun) {
        return sun ? BloomSkyPipeline.select(base, true) : BloomSkyPipeline.select(base);
    }

    void checkInvalid(BloomItemPipeline base) {
        format(GpuFormat.RGBA8_UNORM);
        assertSame(base, select(base, false));
    }

    void format(GpuFormat format) {
        pass.when(BloomPass::format).thenReturn(format);
    }
}
