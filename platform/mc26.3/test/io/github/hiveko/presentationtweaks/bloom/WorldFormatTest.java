package io.github.hiveko.presentationtweaks.bloom;

import static io.github.hiveko.presentationtweaks.StaticCalls.assertCalls;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import io.github.hiveko.presentationtweaks.fxaa.FxaaCompat;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.PostPass;
import org.junit.jupiter.api.Test;

class WorldFormatTest {
    @Test
    void usesTheWorldPictureAndSkipsUnsupportedPostFormats() throws Exception {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var client = mock(Minecraft.class);
        var renderer = mock(GameRenderer.class, RETURNS_DEEP_STUBS);
        var field = Minecraft.class.getDeclaredField("gameRenderer");
        field.setAccessible(true);
        field.set(client, renderer);
        var main = renderer.mainRenderTarget();
        var original = mock(RenderTarget.class, RETURNS_DEEP_STUBS);
        var passes = List.of(mock(PostPass.class));
        var moon = mock(RenderPipeline.class);
        var sun = mock(RenderPipeline.class);
        try (var fx = mockStatic(FxaaCompat.class); var render = mockStatic(RenderSystem.class);
             var sky = mockStatic(BloomSkyPipeline.class)) {
            assertEquals(0, BloomPreload.post(client, passes));
            BloomPreload.sky(client);
            fx.when(() -> FxaaCompat.colorOwner(main)).thenReturn(original);
            when(original.getColorTextureView().texture().getFormat()).thenReturn(GpuFormat.RGBA8_UNORM);
            assertEquals(0, BloomPreload.post(client, passes));
            when(original.getColorTextureView().texture().getFormat()).thenReturn(GpuFormat.RGBA16_FLOAT);
            assertEquals(0, BloomPreload.post(client, passes));
            sky.when(() -> BloomSkyPipeline.variant(any(), eq(GpuFormat.RGBA16_FLOAT))).thenReturn(moon);
            sky.when(() -> BloomSkyPipeline.variant(any(), eq(GpuFormat.RGBA16_FLOAT), eq(true))).thenReturn(sun);
            BloomPreload.sky(client);
            assertCalls(render, () -> RenderSystem.getCompiledPipelineNullable(moon));
            assertCalls(render, () -> RenderSystem.getCompiledPipelineNullable(sun));
        }
    }
}
