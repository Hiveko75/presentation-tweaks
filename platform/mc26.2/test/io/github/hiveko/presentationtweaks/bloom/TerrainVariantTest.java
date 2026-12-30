package io.github.hiveko.presentationtweaks.bloom;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class TerrainVariantTest {

    @BeforeAll
    static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void onlyReplacesOpaqueSodiumPipelinesWhenCompilationSucceeds() {
        var base = spy(RenderPipelines.OPAQUE_PARTICLE);
        doReturn(Identifier.parse("sodium:blocks/block_layer_opaque")).when(base).getFragmentShader();
        var format = new WorldFormat(GpuFormat.RGBA16_FLOAT, false);
        try (var pass = mockStatic(BloomPass.class); var dark = mockStatic(BloomDark.class);
             var render = mockStatic(RenderSystem.class); var setup = mockStatic(MarkSetup.class)) {
            assertSame(base, BloomTerrainPipeline.select(base));
            pass.when(BloomPass::marking).thenReturn(true);
            assertSame(base, BloomTerrainPipeline.select(base));
            pass.when(BloomPass::format).thenReturn(format);
            assertNull(BloomTerrainPipeline.select(null));
            assertSame(RenderPipelines.TRANSLUCENT_PARTICLE, BloomTerrainPipeline.select(RenderPipelines.TRANSLUCENT_PARTICLE));
            assertSame(RenderPipelines.OPAQUE_PARTICLE, BloomTerrainPipeline.select(RenderPipelines.OPAQUE_PARTICLE));
            assertSame(base, BloomTerrainPipeline.select(base));
            setup.when(() -> MarkSetup.compiles(any())).thenReturn(true);
            var active = BloomTerrainPipeline.select(base);
            assertNotSame(base, active);
            assertSame(active, BloomTerrainPipeline.select(base));
            assertTrue(active.getShaderDefines().flags().contains("PT_BLOOM"));
            dark.when(BloomDark::test).thenReturn(true);
            var night = BloomTerrainPipeline.select(base);
            assertNotSame(active, night);
            assertTrue(night.getShaderDefines().flags().contains("PT_BLOOM_DARK"));
            assertArrayEquals(base.getVertexFormatBindings(), night.getVertexFormatBindings());
            setup.when(() -> MarkSetup.compiles(any())).thenThrow(new IllegalStateException("device lost"));
            assertSame(base, BloomTerrainPipeline.select(base));
        }
    }

    @Test
    void distinguishesNativeFloatTargetsFromTheGlOverride() {
        var target = mock(RenderTarget.class);
        var texture = mock(GpuTexture.class);
        when(target.getColorTexture()).thenReturn(texture);
        try (var made = mockConstruction(TextureTarget.class)) {
            for (var token : new GpuFormat[]{GpuFormat.RGBA16_FLOAT, GpuFormat.RGBA32_FLOAT}) {
                when(texture.getFormat()).thenReturn(token);
                var format = WorldFormat.of(target);
                assertNotNull(format);
                assertFalse(format.gl());
                assertEquals(token == GpuFormat.RGBA32_FLOAT ? 1 : 0, format.index());
                assertTrue(format.suffix().endsWith("_float"));
                assertSame(format.glowTarget("probe", 8, 8), made.constructed().getLast());
            }
        }
    }
}
