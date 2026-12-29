package io.github.hiveko.presentationtweaks.skyfade;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import org.junit.jupiter.api.Test;

class CloudAllocationTest {
    @Test
    void skipsMinimisedFramesAndReplacesOnlyMismatchedTargets() {
        var main = mock(RenderTarget.class, RETURNS_DEEP_STUBS);
        var source = main.getColorTexture();
        try (var system = mockStatic(RenderSystem.class, RETURNS_DEEP_STUBS);
             var targets = mockConstruction(TextureTarget.class, withSettings().defaultAnswer(RETURNS_DEEP_STUBS),
                     (picture, call) -> {
                         picture.width = (int) call.arguments().get(1);
                         picture.height = (int) call.arguments().get(2);
                     })) {
            assertNull(CloudTexture.prepare(main));
            main.width = 800;
            when(source.getWidth(0)).thenReturn(800);
            assertNull(CloudTexture.prepare(main));
            main.height = 600;
            when(source.getHeight(0)).thenReturn(600);
            var first = CloudTexture.prepare(main);
            assertNotNull(first);
            assertSame(first, CloudTexture.prepare(main));
            main.height = 610;
            when(source.getHeight(0)).thenReturn(610);
            var second = CloudTexture.prepare(main);
            assertNotSame(first, second);
            verify(first).destroyBuffers();
            main.width = 810;
            when(source.getWidth(0)).thenReturn(810);
            var third = CloudTexture.prepare(main);
            verify(second).destroyBuffers();
            assertEquals(3, targets.constructed().size());
            when(third.getDepthTexture()).thenReturn(null);
            assertNull(CloudTexture.prepare(main));
            when(third.getColorTexture()).thenReturn(null);
            assertNull(CloudTexture.prepare(main));
        }
    }
}
