package io.github.hiveko.presentationtweaks.bloom;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.*;

import com.mojang.renderpearl.api.GpuFormat;
import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import org.mockito.MockedStatic;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import java.util.List;

final class SkyAttachments {
    private final RenderPassLayout.Subpass target = mock(RenderPassLayout.Subpass.class, RETURNS_DEEP_STUBS);

    SkyAttachments(MockedStatic<BloomPass> pass) {
        // This release tracks precision per render pass, independently of the frame format.
        pass.when(BloomPass::format).thenReturn(GpuFormat.RGBA8_UNORM);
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
