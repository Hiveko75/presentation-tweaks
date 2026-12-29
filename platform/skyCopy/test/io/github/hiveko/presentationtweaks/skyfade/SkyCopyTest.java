package io.github.hiveko.presentationtweaks.skyfade;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import org.junit.jupiter.api.Test;

class SkyCopyTest {
    @Test
    void exposesColourViewsOnlyAfterAllocation() {
        var main = mock(RenderTarget.class, RETURNS_DEEP_STUBS);
        var source = main.getColorTexture();
        try (var copy = mockStatic(SkyCopy.class);
             var targets = mockConstruction(TextureTarget.class, withSettings().defaultAnswer(RETURNS_DEEP_STUBS))) {
            assertNull(SkyTexture.view());
            assertNull(SkyTexture.paused());
            var target = SkyTexture.create(640, 480, source.getFormat());
            var fallback = SkyTexture.fallback();
            copy.when(SkyCopy::current).thenReturn(target);
            copy.when(SkyCopy::paused).thenReturn(fallback);
            assertSame(target.getColorTextureView(), SkyTexture.view());
            assertSame(fallback.getColorTextureView(), SkyTexture.paused());
            assertEquals(2, targets.constructed().size());
        }
    }

    @Test
    void validCopiesAreReusedUntilTheViewportChanges() {
        var main = mock(RenderTarget.class, RETURNS_DEEP_STUBS);
        var source = main.getColorTexture();
        var copy = mock(TextureTarget.class, RETURNS_DEEP_STUBS);
        copy.width = 800;
        copy.height = 600;
        var paused = mock(TextureTarget.class);
        try (var textures = mockStatic(SkyTexture.class);
             var render = mockStatic(RenderSystem.class, RETURNS_DEEP_STUBS);
             var sky = mockStatic(SkyFade.class)) {
            textures.when(SkyTexture::fallback).thenThrow(new IllegalStateException()).thenReturn(paused);
            assertNull(SkyCopy.paused());
            assertSame(paused, SkyCopy.paused());
            assertSame(paused, SkyCopy.paused());
            textures.verify(SkyTexture::fallback, times(2));
            SkyCopy.copyFrom(mock(RenderTarget.class));
            when(source.isClosed()).thenReturn(true, false);
            SkyCopy.copyFrom(main);
            when(source.getWidth(0)).thenReturn(0);
            SkyCopy.copyFrom(main);
            when(source.getWidth(0)).thenReturn(800);
            SkyCopy.copyFrom(main);
            assertNull(SkyCopy.current());
            when(source.getHeight(0)).thenReturn(600);
            var format = source.getFormat();
            when(copy.getColorTexture().getFormat()).thenReturn(format);
            textures.when(() -> SkyTexture.create(800, 600, format)).thenReturn(copy);
            var encoder = RenderSystem.getDevice().createCommandEncoder();
            SkyCopy.copyFrom(main);
            assertSame(copy, SkyCopy.current());
            SkyCopy.copyFrom(main);
            textures.verify(() -> SkyTexture.create(800, 600, format));
            var skyTexture = copy.getColorTexture();
            verify(encoder, times(2)).copyTextureToTexture(source, skyTexture, 0, 0, 0, 0, 0, 800, 600);
            sky.verify(SkyFade::skyCopied, times(2));
            when(source.getWidth(0)).thenReturn(1024);
            var resized = mock(TextureTarget.class);
            textures.when(() -> SkyTexture.create(1024, 600, format)).thenReturn(resized);
            SkyCopy.copyFrom(main);
            verify(copy).destroyBuffers();
            assertNull(SkyCopy.current());
            sky.verify(SkyFade::skyCopied, times(2));
        }
    }
}
