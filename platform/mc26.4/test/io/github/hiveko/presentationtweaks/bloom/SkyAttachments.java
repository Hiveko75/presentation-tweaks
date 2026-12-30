package io.github.hiveko.presentationtweaks.bloom;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.*;

import com.mojang.renderpearl.api.GpuFormat;
import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import org.mockito.MockedStatic;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import java.lang.invoke.MethodHandles;
import java.util.List;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.pipeline.variant.ParticleRenderPipelineVariant;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;

final class SkyAttachments {
    private final RenderPassLayout.Subpass target = mock(RenderPassLayout.Subpass.class, RETURNS_DEEP_STUBS);

    SkyAttachments(MockedStatic<BloomPass> pass) {
        // This release tracks precision per render pass, independently of the frame format.
        pass.when(BloomPass::format).thenReturn(GpuFormat.RGBA8_UNORM);
    }

    static RenderPipeline framePipeline(RenderType frame) throws ReflectiveOperationException {
        // The test JVM has no Mixin accessor. Read the same field as RenderTypeAccessor.
        var lookup = MethodHandles.privateLookupIn(RenderType.class, MethodHandles.lookup());
        return (RenderPipeline) lookup.findVarHandle(RenderType.class, "nonOitPipeline", RenderPipeline.class).get(frame);
    }

    static RenderPipeline particle(boolean glow) {
        var variant = glow ? ParticleRenderPipelineVariant.TRANSLUCENT : ParticleRenderPipelineVariant.OPAQUE;
        return RenderPipelines.particle(new RenderPipelines.ParticleParameters(variant, null));
    }

    static RenderPipeline celestial(boolean sun) {
        var base = RenderPipelines.sky(new RenderPipelines.SkyParameters(SkyRenderer.SkyElement.CELESTIAL));
        return BloomSkyPipeline.variant(base, sun);
    }

    Object select(BloomItemPipeline base, boolean sun) {
        return sun ? BloomSkyPipeline.select(base, target, true) : BloomSkyPipeline.select(base, target);
    }

    void checkInvalid(BloomItemPipeline base) {
        assertSame(base, BloomSkyPipeline.select(base, null));
        assertSame(base, select(base, false));
        when(target.colorAttachments().size()).thenReturn(1);
        when(target.colorAttachments().getByte(0)).thenReturn((byte) -1, (byte) 1, (byte) 0);
        format(GpuFormat.RGBA8_UNORM);
        for (int i = 0; i < 3; i++) assertSame(base, select(base, false));
    }

    void format(GpuFormat format) {
        when(target.renderPassLayout().attachmentFormats()).thenReturn(List.of(format));
    }
}
