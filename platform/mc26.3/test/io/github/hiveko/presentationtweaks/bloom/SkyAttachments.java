package io.github.hiveko.presentationtweaks.bloom;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.*;

import com.mojang.renderpearl.api.GpuFormat;
import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import org.mockito.MockedStatic;


record SkyAttachments(MockedStatic<BloomPass> pass) {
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
