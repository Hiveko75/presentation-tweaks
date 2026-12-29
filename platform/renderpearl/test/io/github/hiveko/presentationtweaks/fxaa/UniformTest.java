package io.github.hiveko.presentationtweaks.fxaa;

import static io.github.hiveko.presentationtweaks.StaticCalls.assertCalls;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import io.github.hiveko.presentationtweaks.mixin.fxaa.PostChainAccessor;
import io.github.hiveko.presentationtweaks.mixin.fxaa.PostPassAccessor;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import org.junit.jupiter.api.Test;

class UniformTest {
    @Test
    void replacesReadOnlyBuffersAndSkipsIdenticalUploads() {
        var pass = mock(PostPassAccessor.class);
        var map = new HashMap<String, GpuBuffer>();
        when(pass.presentationTweaks$customUniforms()).thenReturn(map);
        FxaaUniforms.write(pass, "Test", 1f);
        assertTrue(map.isEmpty());
        var old = mock(GpuBuffer.class);
        when(old.size()).thenReturn(8L);
        map.put("Test", old);
        var current = mock(GpuBuffer.class, RETURNS_DEEP_STUBS);
        when(current.size()).thenReturn(8L);
        when(current.usage()).thenReturn(UniformUsage.COPY_DST);
        try (var render = mockStatic(RenderSystem.class, RETURNS_DEEP_STUBS)) {
            var device = RenderSystem.getDevice();
            when(device.createBuffer(any(), anyInt(), any(ByteBuffer.class))).thenAnswer(call -> {
                ByteBuffer data = call.getArgument(2);
                assertEquals(2f, data.getFloat());
                assertEquals(0f, data.getFloat());
                return current;
            });
            FxaaUniforms.write(pass, "Test", 2f);
            verify(old).close();
            assertSame(current, map.get("Test"));
            var encoder = device.createCommandEncoder();
            FxaaUniforms.write(pass, "Test", 2f);
            verifyNoInteractions(encoder);
            var slice = current.slice();
            doAnswer(call -> {
                ByteBuffer data = call.getArgument(1);
                assertEquals(8, data.remaining());
                assertEquals(3f, data.getFloat());
                assertEquals(5f, data.getFloat());
                return null;
            }).when(encoder).writeToBuffer(eq(slice), any(ByteBuffer.class));
            FxaaUniforms.write(pass, "Test", 3f, 5f, 7f);
            FxaaUniforms.write(pass, "Test", 3f, 5f);
            verify(encoder).writeToBuffer(eq(slice), any(ByteBuffer.class));
            var closed = mock(GpuBuffer.class);
            when(closed.size()).thenReturn(8L);
            when(closed.isClosed()).thenReturn(true);
            map.put("Test", closed);
            FxaaUniforms.write(pass, "Test", 2f);
            verify(closed, never()).close();
            assertSame(current, map.get("Test"));
        }
    }

    @Test
    void returnsTheHudElementWhenThePostPassIsAbandoned() {
        var chain = mock(PostChain.class, withSettings().extraInterfaces(PostChainAccessor.class));
        var pass = mock(PostPass.class, withSettings().extraInterfaces(PostPassAccessor.class));
        when(((PostChainAccessor) chain).presentationTweaks$passes()).thenReturn(List.of(pass));
        var access = (PostPassAccessor) pass;
        var map = new HashMap<String, GpuBuffer>();
        when(access.presentationTweaks$customUniforms()).thenReturn(map);
        FxaaUniforms.update(chain, 0.75f, 0.25f, 0.125f);
        verify(access).presentationTweaks$customUniforms();
        var inputs = new ArrayList<PostPass.Input>();
        when(access.presentationTweaks$inputs()).thenReturn(inputs);
        var renderer = mock(GameRenderer.class);
        var hud = mock(HudVignette.class, RETURNS_DEEP_STUBS);
        var element = new Object();
        when(hud.element()).thenReturn(element);
        when(hud.color()).thenReturn(0xff00ff00);
        var vignette = new FxaaVignette();
        try (var finder = mockStatic(VignetteFinder.class); var uniforms = mockStatic(FxaaUniforms.class)) {
            vignette.beginFrame();
            vignette.prepare(chain, renderer);
            vignette.giveBack(chain);
            map.put("FxaaVignette", mock(GpuBuffer.class));
            var other = mock(PostPass.Input.class);
            inputs.add(other);
            vignette.prepare(chain, renderer);
            assertFalse(vignette.took(element));
            var file = mock(PostPass.Input.class);
            when(file.samplerName()).thenReturn("Vignette");
            inputs.add(file);
            vignette.prepare(chain, renderer);
            var wrapped = assertInstanceOf(VignetteInput.class, inputs.getLast());
            assertSame(other, inputs.getFirst());
            finder.when(() -> VignetteFinder.fullScreenVignette(renderer)).thenReturn(hud);
            vignette.prepare(chain, renderer);
            assertSame(wrapped, inputs.getLast());
            assertTrue(vignette.took(element));
            assertCalls(uniforms, () -> FxaaUniforms.write(access, "FxaaVignette", 0f, 1f, 0f, 1f));
            vignette.giveBack(chain);
            assertFalse(vignette.took(element));
            vignette.prepare(chain, renderer);
            vignette.finish(true);
            assertTrue(vignette.took(element));
            vignette.beginFrame();
            assertFalse(vignette.took(element));
        }
    }
}
