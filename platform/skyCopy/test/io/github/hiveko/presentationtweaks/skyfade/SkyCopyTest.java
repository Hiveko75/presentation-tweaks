package io.github.hiveko.presentationtweaks.skyfade;

import static io.github.hiveko.presentationtweaks.StaticCalls.assertCalls;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import org.junit.jupiter.api.Test;
import io.github.hiveko.presentationtweaks.skyfade.mixin.DefaultChunkRendererMixin;
import java.lang.invoke.MethodHandles;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

class SkyCopyTest {
    @Test
    void bindsCloudViewsAsAPairAndNeverTouchesShaderPacks() throws Throwable {
        var owner = DefaultChunkRendererMixin.class;
        var method = java.util.Arrays.stream(owner.getDeclaredMethods())
                .filter(m -> m.getName().equals("skyFade$bindSky")).findFirst().orElseThrow();
        var bind = MethodHandles.privateLookupIn(owner, MethodHandles.lookup()).unreflect(method)
                .bindTo(new DefaultChunkRendererMixin() {});
        var bindings = new ArrayList<Map.Entry<String, Object>>();
        // 26.2 uses bindTexture and 26.3 uses setUniform with the same sampler contract.
        var pass = mock(method.getParameterTypes()[1], call -> {
            String name = call.getMethod().getName();
            if (name.equals("bindTexture") || name.equals("setUniform")) {
                bindings.add(Map.entry(call.getArgument(0), call.getArgument(1)));
            }
            return RETURNS_DEFAULTS.answer(call);
        });
        var main = mock(RenderTarget.class, RETURNS_DEEP_STUBS);
        var fallback = mock(RenderTarget.class, RETURNS_DEEP_STUBS).getColorTextureView();
        var image = main.getColorTextureView();
        var color = mock(RenderTarget.class, RETURNS_DEEP_STUBS).getColorTextureView();
        var depth = main.getDepthTextureView();
        try (var sky = mockStatic(SkyFade.class); var source = mockStatic(SkyTexture.class);
             var clouds = mockStatic(CloudTexture.class); var render = mockStatic(RenderSystem.class, RETURNS_DEEP_STUBS)) {
            sky.when(SkyFade::shaderPack).thenReturn(true, false);
            bind.invoke(null, pass);
            clouds.verifyNoInteractions();
            bind.invoke(null, pass);
            assertTrue(bindings.isEmpty());
            source.when(SkyTexture::paused).thenReturn(fallback);
            clouds.when(CloudTexture::color).thenReturn(color);
            bind.invoke(null, pass);
            assertEquals(List.of(Map.entry(ShaderPatch.SAMPLER, fallback), Map.entry(ShaderPatch.CLOUDS, fallback),
                    Map.entry(ShaderPatch.CLOUDS_DEPTH, fallback)), bindings);
            bindings.clear();
            sky.when(SkyFade::skyReady).thenReturn(true);
            source.when(SkyTexture::view).thenReturn(image);
            clouds.when(CloudTexture::depth).thenReturn(depth);
            bind.invoke(null, pass);
            assertEquals(List.of(Map.entry(ShaderPatch.SAMPLER, image), Map.entry(ShaderPatch.CLOUDS, color),
                    Map.entry(ShaderPatch.CLOUDS_DEPTH, depth)), bindings);
        }
    }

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
            assertCalls(textures, SkyTexture::fallback, times(2));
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
            assertCalls(textures, () -> SkyTexture.create(800, 600, format));
            var skyTexture = copy.getColorTexture();
            verify(encoder, times(2)).copyTextureToTexture(source, skyTexture, 0, 0, 0, 0, 0, 800, 600);
            assertCalls(sky, SkyFade::skyCopied, times(2));
            when(source.getWidth(0)).thenReturn(1024);
            var resized = mock(TextureTarget.class);
            textures.when(() -> SkyTexture.create(1024, 600, format)).thenReturn(resized);
            SkyCopy.copyFrom(main);
            verify(copy).destroyBuffers();
            assertNull(SkyCopy.current());
            assertCalls(sky, SkyFade::skyCopied, times(2));
        }
    }
}
