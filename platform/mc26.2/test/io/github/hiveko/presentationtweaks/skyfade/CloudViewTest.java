package io.github.hiveko.presentationtweaks.skyfade;

import static io.github.hiveko.presentationtweaks.StaticCalls.assertCalls;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import org.junit.jupiter.api.Test;

class CloudViewTest {
    @Test
    void rejectsClosedSourcesAndExposesOnlyCompletedViews() {
        var main = mock(RenderTarget.class, RETURNS_DEEP_STUBS);
        var source = main.getColorTexture();
        try (var copy = mockStatic(SkyCopy.class); var pass = mockStatic(CloudPass.class);
             var render = mockStatic(RenderSystem.class, RETURNS_DEEP_STUBS);
             var targets = mockConstruction(TextureTarget.class, withSettings().defaultAnswer(RETURNS_DEEP_STUBS))) {
            CloudTexture.copySky(main);
            assertCalls(copy, () -> SkyCopy.copyFrom(main));
            pass.when(CloudPass::drawn).thenReturn(true);
            assertNull(CloudTexture.color());
            assertNull(CloudTexture.depth());
            when(source.isClosed()).thenReturn(true, false);
            when(source.getWidth(0)).thenReturn(320);
            when(source.getHeight(0)).thenReturn(240);
            assertNull(CloudTexture.prepare(main));
            var target = CloudTexture.prepare(main);
            assertSame(targets.constructed().getFirst(), target);
            assertSame(target.getColorTextureView(), CloudTexture.color());
            assertSame(target.getDepthTextureView(), CloudTexture.depth());
            target.width = 320;
            target.height = 240;
            assertSame(target, CloudTexture.prepare(main));
            verify(target, never()).destroyBuffers();
            when(source.getWidth(0)).thenReturn(640);
            assertNotSame(target, CloudTexture.prepare(main));
            verify(target).destroyBuffers();
            assertEquals(2, targets.constructed().size());
            pass.when(CloudPass::drawn).thenReturn(false);
            assertNull(CloudTexture.color());
            assertNull(CloudTexture.depth());
            when(main.getColorTexture()).thenReturn(null);
            assertNull(CloudTexture.prepare(main));
        }
    }
}
