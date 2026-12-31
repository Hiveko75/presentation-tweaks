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
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkMeshFormats;
import net.fabricmc.loader.api.FabricLoader;
import io.github.hiveko.presentationtweaks.mixin.bloom.BloomPostPassAccessor;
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
            var post = mock(PostPass.class, withSettings().extraInterfaces(BloomPostPassAccessor.class));
            when(((BloomPostPassAccessor) post).presentationTweaks$bloomPipeline()).thenReturn(sun);
            assertEquals(1, BloomPreload.post(client, List.of(passes.getFirst(), post)));
            var loader = mock(FabricLoader.class);
            try (var fabric = mockStatic(FabricLoader.class); var checks = mockStatic(BloomTerrainChecks.class);
                 var variants = mockStatic(BloomTerrainPipeline.class)) {
                fabric.when(FabricLoader::getInstance).thenReturn(loader);
                checks.when(() -> BloomTerrainChecks.matches(eq("sodium"), eq("0.9.4+mc26.3"), anyMap())).thenReturn(true);
                when(original.getColorTexture().getFormat()).thenReturn(GpuFormat.RGBA8_UNORM);
                BloomTerrainPreload.run(client);
                variants.verifyNoInteractions();
                var programs = Class.forName(BloomTerrainPreload.class.getName() + "$Programs");
                try (var formats = mockStatic(ChunkMeshFormats.class, RETURNS_DEEP_STUBS);
                     var prepared = mockConstruction(programs, withSettings().defaultAnswer(call ->
                             "of".equals(call.getMethod().getName()) ? moon : RETURNS_DEFAULTS.answer(call)))) {
                    when(original.getColorTexture().getFormat()).thenReturn(GpuFormat.RGBA16_FLOAT, GpuFormat.RGBA32_FLOAT);
                    variants.when(() -> BloomTerrainPipeline.variant(moon, GpuFormat.RGBA16_FLOAT)).thenReturn(sun);
                    variants.when(() -> BloomTerrainPipeline.variant(moon, GpuFormat.RGBA32_FLOAT)).thenReturn(moon);
                    BloomTerrainPreload.run(client);
                    BloomTerrainPreload.run(client);
                    assertEquals(2, prepared.constructed().size());
                    assertCalls(variants, () -> BloomTerrainPipeline.variant(moon, GpuFormat.RGBA16_FLOAT), times(2));
                    assertCalls(variants, () -> BloomTerrainPipeline.variant(moon, GpuFormat.RGBA32_FLOAT), times(2));
                    assertCalls(render, () -> RenderSystem.getCompiledPipelineNullable(sun), times(3));
                }
            }
        }
    }

    @Test
    void improvedTransparencyStillPausesBloomHere() throws ReflectiveOperationException {
        var mc = mock(Minecraft.class);
        assertFalse(SeeThroughMarks.pausesBloom(mc));
        var options = mock(net.minecraft.client.Options.class, RETURNS_DEEP_STUBS);
        var field = Minecraft.class.getField("options");
        field.setAccessible(true);
        field.set(mc, options);
        when(options.improvedTransparency().get()).thenReturn(true);
        assertTrue(SeeThroughMarks.pausesBloom(mc));
    }
}
