package io.github.hiveko.presentationtweaks.fxaa;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import io.github.hiveko.presentationtweaks.mixin.fxaa.PostPassAccessor;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.PostPass;
import org.junit.jupiter.api.Test;

class DepthCaptureTest {

    @Test
    void replacesOnlyTheWorldSamplerAndRejectsStaleDepth() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var renderer = mock(GameRenderer.class);
        var main = mock(RenderTarget.class);
        var source = mock(GpuTexture.class);
        var copy = mock(GpuTexture.class);
        var view = mock(GpuTextureView.class);
        when(main.getDepthTexture()).thenReturn(source);
        var normal = mock(PostPass.Input.class);
        var world = mock(PostPass.Input.class);
        when(world.samplerName()).thenReturn("WorldDepth");
        when(world.bilinear()).thenReturn(true);
        var pass = mock(PostPass.class, withSettings().extraInterfaces(PostPassAccessor.class));
        var inputs = new ArrayList<>(List.of(normal, world));
        when(((PostPassAccessor) pass).presentationTweaks$inputs()).thenReturn(inputs);
        var passes = List.of(pass);
        try (var bloom = mockStatic(BloomPass.class); var game = mockStatic(FxaaGame.class);
             var render = mockStatic(RenderSystem.class, RETURNS_DEEP_STUBS)) {
            game.when(() -> FxaaGame.mainTarget(renderer)).thenReturn(main);
            var device = RenderSystem.getDevice();
            when(device.createTexture(anyString(), anyInt(), any(), anyInt(), anyInt(), anyInt(), anyInt())).thenReturn(copy);
            when(device.createTextureView(copy)).thenReturn(view);
            WorldDepth.beginFrame();
            WorldDepth.keep(renderer);
            assertThrows(IllegalStateException.class, () -> WorldDepth.prepare(passes));
            bloom.when(BloomPass::marking).thenReturn(true);
            WorldDepth.keep(renderer);
            WorldDepth.prepare(passes);
            var mapped = inputs.getLast();
            assertNotSame(world, mapped);
            assertSame(normal, inputs.getFirst());
            assertEquals("WorldDepth", mapped.samplerName());
            assertTrue(mapped.bilinear());
            assertSame(view, mapped.texture(Map.of()));
            mapped.addToPass(null, Map.of());
            mapped.cleanup(Map.of());
            verify(world).addToPass(null, Map.of());
            verify(world).cleanup(Map.of());
            WorldDepth.beginFrame();
            assertThrows(IllegalStateException.class, () -> WorldDepth.prepare(passes));
            WorldDepth.keep(renderer);
            WorldDepth.prepare(passes);
            assertSame(mapped, inputs.getLast());
            verify(device).createTextureView(copy);
            when(view.isClosed()).thenReturn(true);
            assertNull(mapped.texture(Map.of()));
            WorldDepth.release();
            verify(view).close();
            verify(copy).close();
            assertNull(mapped.texture(Map.of()));
            when(main.getDepthTexture()).thenReturn(null);
            WorldDepth.keep(renderer);
            assertThrows(IllegalStateException.class, () -> WorldDepth.prepare(passes));
        } finally {
            WorldDepth.release();
        }
    }
}
