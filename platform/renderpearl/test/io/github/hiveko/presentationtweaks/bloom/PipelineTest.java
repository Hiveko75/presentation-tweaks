package io.github.hiveko.presentationtweaks.bloom;

import static io.github.hiveko.presentationtweaks.StaticCalls.assertCalls;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import io.github.hiveko.presentationtweaks.mixin.bloom.RenderTypeAccessor;
import java.lang.invoke.MethodHandles;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.client.renderer.rendertype.LayeringTransform;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class PipelineTest {
    @Test
    void realFramePipelineSupportsTheBackingMark() throws ReflectiveOperationException {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var frame = RenderTypes.entitySolidZOffsetForward(TextureAtlas.LOCATION_BLOCKS);
        var base = SkyAttachments.framePipeline(frame);
        var vertex = Identifier.withDefaultNamespace("core/entity");
        var fragment = Identifier.fromNamespaceAndPath("presentation-tweaks", "core/bloom_item_mark");
        assertEquals(vertex, base.getShaders().get(ShaderType.VERTEX));
        assertEquals(1, base.getColorTargetStates().size());
        assertNotNull(base.getDepthStencilState());
        assertFalse(base.getShaderDefines().flags().contains("EMISSIVE"));

        for (int variant : new int[] {MarkShaders.FRAME, MarkShaders.FRAME_DARK}) {
            var mark = BloomItemPipeline.create(base, variant, GpuFormat.RGBA16_FLOAT);
            assertEquals(vertex, mark.getShaders().get(ShaderType.VERTEX));
            assertEquals(fragment, mark.getShaders().get(ShaderType.FRAGMENT));
            assertEquals(base.getVertexFormatBindings(), mark.getVertexFormatBindings());
            assertEquals(base.getDepthStencilState().depthTest(), mark.getDepthStencilState().depthTest());
            assertFalse(mark.getDepthStencilState().writeDepth());
            assertEquals(1, mark.getColorTargetStates().size());
            assertEquals(ColorTargetState.WRITE_ALPHA, mark.getColorTargetStates().getFirst().writeMask());
            assertTrue(mark.getShaderDefines().flags().contains("PT_BLOOM_FRAME"));
            assertEquals(variant == MarkShaders.FRAME_DARK, mark.getShaderDefines().flags().contains("PT_BLOOM_DARK"));
            assertEquals("0.5", mark.getShaderDefines().values().get("PT_BLOOM_ITEM_GAIN"));
            assertForwardLayering(mark);
        }
    }

    private static void assertForwardLayering(BloomItemPipeline mark) throws ReflectiveOperationException {
        // Only the Mixin factory is unavailable in this JVM. Capture the real setup passed to it.
        var setup = ArgumentCaptor.forClass(RenderSetup.class);
        try (var factory = mockStatic(RenderTypeAccessor.class)) {
            MarkSetup.frame(mark, TextureAtlas.LOCATION_BLOCKS);
            assertCalls(factory, () -> RenderTypeAccessor.pt$create(anyString(), setup.capture()));
        }
        var lookup = MethodHandles.privateLookupIn(RenderSetup.class, MethodHandles.lookup());
        var layering = lookup.findVarHandle(RenderSetup.class, "layeringTransform", LayeringTransform.class);
        assertSame(LayeringTransform.VIEW_OFFSET_Z_LAYERING_FORWARD, layering.get(setup.getValue()));
    }

    @Test
    void markCompilationDistinguishesMissingResultsFromDriverErrors() throws ReflectiveOperationException {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var ready = java.util.Arrays.stream(MarkSetup.class.getDeclaredMethods())
                .filter(m -> m.getName().equals("ready")).findFirst().orElseThrow();
        var failures = new java.util.ArrayList<RuntimeException>();
        java.util.function.Consumer<RuntimeException> record = failures::add;
        // Only 26.4 needs a separate render subpass.
        var pipeline = mock(ready.getParameterTypes()[0]);
        Object[] args = ready.getParameterCount() == 3 ? new Object[]{pipeline, "item", record}
                : new Object[]{pipeline, null, "item", record};
        var failure = new IllegalArgumentException("driver");
        try (var render = mockStatic(RenderSystem.class)) {
            assertEquals(false, ready.invoke(null, args));
            assertInstanceOf(IllegalStateException.class, failures.getFirst());
        }
        try (var render = mockStatic(RenderSystem.class, call -> { throw failure; })) {
            assertEquals(false, ready.invoke(null, args));
            assertSame(failure, failures.getLast());
        }
        try (var render = mockStatic(RenderSystem.class, RETURNS_DEEP_STUBS)) {
            assertEquals(true, ready.invoke(null, args));
            assertEquals(2, failures.size());
        }
    }

    @Test
    void variantsPreserveTheVertexLayoutAndAlterOnlyTheirOwnShaderFlags() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var solid = SkyAttachments.particle(false);
        var format = GpuFormat.RGBA16_FLOAT;
        var item = BloomItemPipeline.create(solid, 1, format);
        var creature = new BloomCreaturePipeline(solid, new MarkShaders.Rules(true, true, "", format));
        assertEquals(solid.getVertexFormatBindings(), item.getVertexFormatBindings());
        assertEquals(solid.getVertexFormatBindings(), creature.getVertexFormatBindings());
        assertTrue(item.getShaderDefines().flags().contains("PT_BLOOM_ITEM"));
        assertTrue(creature.getShaderDefines().flags().contains("PT_BLOOM_CREATURE"));
        assertTrue(creature.getShaderDefines().flags().contains("PT_BLOOM_DARK"));
        assertFalse(solid.getShaderDefines().flags().contains("PT_BLOOM_ITEM"));
        assertEquals(ColorTargetState.WRITE_ALPHA, item.getColorTargetStates().getFirst().writeMask());
        assertEquals(ColorTargetState.WRITE_ALPHA, creature.getColorTargetStates().getFirst().writeMask());
        var moon = SkyAttachments.celestial(false);
        var sun = SkyAttachments.celestial(true);
        assertFalse(moon.getShaderDefines().flags().contains("PT_SUN"));
        assertTrue(sun.getShaderDefines().flags().contains("PT_SUN"));
        assertNotSame(moon, sun);
        var transparent = SkyAttachments.particle(true);
        try (var pass = mockStatic(BloomPass.class); var dark = mockStatic(BloomDark.class);
             var particles = mockStatic(BloomParticles.class);
             var render = mockStatic(RenderSystem.class, RETURNS_DEEP_STUBS)) {
            pass.when(BloomPass::format).thenReturn(format);
            particles.when(BloomParticles::on).thenReturn(true);
            render.when(RenderSystem::isOnRenderThread).thenReturn(true);
            var ambient = BloomParticlePipeline.select(solid, false);
            var glow = BloomParticlePipeline.select(transparent, true);
            assertSame(solid, assertInstanceOf(BloomParticlePipeline.class, ambient).base());
            assertSame(transparent, assertInstanceOf(BloomParticlePipeline.class, glow).base());
            assertTrue(glow.getShaderDefines().flags().contains("PT_BLOOM_PARTICLE_ADD"));
            assertFalse(ambient.getShaderDefines().flags().contains("PT_BLOOM_PARTICLE_ADD"));
            BloomParticlePipeline.reloaded();
            assertSame(ambient, BloomParticlePipeline.select(solid, false));
        }
    }

    @Test
    void terrainRequiresOneOpaqueSodiumTargetAndRejectsBothKindsOfOitDefine() {
        var base = mock(BloomItemPipeline.class);
        var color = mock(ColorTargetState.class);
        try (var pass = mockStatic(BloomPass.class); var darkness = mockStatic(BloomDark.class);
             var variants = mockConstruction(BloomTerrainPipeline.class)) {
            assertSame(base, BloomTerrainPipeline.select(base));
            pass.when(BloomPass::marking).thenReturn(true);
            pass.when(BloomPass::format).thenReturn(GpuFormat.RGBA16_FLOAT);
            assertNull(BloomTerrainPipeline.select(null));
            assertSame(base, BloomTerrainPipeline.select(base));
            when(base.getColorTargetStates()).thenReturn(List.of(color));
            assertSame(base, BloomTerrainPipeline.select(base));
            when(color.writeAlpha()).thenReturn(true);
            when(color.blendFunction()).thenReturn(Optional.of(BlendFunction.OVERLAY));
            assertSame(base, BloomTerrainPipeline.select(base));
            when(color.blendFunction()).thenReturn(Optional.empty());
            when(base.getShaderDefines()).thenReturn(ShaderDefines.builder().define("TEST").define("VALUE", "1").build());
            assertSame(base, BloomTerrainPipeline.select(base));
            for (String id : List.of("other:block_layer_opaque", "sodium:block_layer_translucent")) {
                when(base.getShaders()).thenReturn(Map.of(ShaderType.FRAGMENT, Identifier.parse(id)));
                assertSame(base, BloomTerrainPipeline.select(base));
            }
            when(base.getShaders()).thenReturn(Map.of(ShaderType.FRAGMENT, Identifier.parse("sodium:block_layer_opaque")));
            var ordinary = base.getShaderDefines();
            assertNotSame(base, BloomTerrainPipeline.select(base));
            when(base.getShaderDefines()).thenReturn(ShaderDefines.builder().define("OIT_TEST").build());
            assertSame(base, BloomTerrainPipeline.select(base));
            when(base.getShaderDefines()).thenReturn(ShaderDefines.builder().define("OIT_WEIGHT", "1").build());
            assertSame(base, BloomTerrainPipeline.select(base));
            when(base.getShaderDefines()).thenReturn(ordinary);
            for (var format : List.of(GpuFormat.RGBA16_FLOAT, GpuFormat.RGBA32_FLOAT)) {
                pass.when(BloomPass::format).thenReturn(format);
                darkness.when(BloomDark::test).thenReturn(false);
                var day = BloomTerrainPipeline.select(base);
                assertNotSame(day, base);
                assertSame(day, BloomTerrainPipeline.select(base));
                darkness.when(BloomDark::test).thenReturn(true);
                assertNotSame(day, BloomTerrainPipeline.select(base));
            }
            assertTrue(variants.constructed().size() >= 2);
        }
    }

    @Test
    void keepsSunAndMoonSeparateAndRefusesIncompatibleAttachments() {
        var loader = mock(FabricLoader.class);
        var base = mock(BloomItemPipeline.class);
        var color = mock(ColorTargetState.class);
        try (var fabric = mockStatic(FabricLoader.class)) {
            fabric.when(FabricLoader::getInstance).thenReturn(loader);
            try (var pass = mockStatic(BloomPass.class); var settings = mockStatic(BloomSettings.class);
                 var variants = mockConstruction(BloomSkyPipeline.class)) {
                var sky = new SkyAttachments(pass);
                assertSame(base, sky.select(base, false));
                pass.when(BloomPass::marking).thenReturn(true);
                assertSame(base, sky.select(base, false));
                settings.when(BloomSettings::sunAndMoon).thenReturn(true);
                assertNull(sky.select(null, false));
                sky.checkInvalid(base);
                sky.format(GpuFormat.RGBA16_FLOAT);
                assertSame(base, sky.select(base, false));
                when(base.getColorTargetStates()).thenReturn(List.of(color));
                assertSame(base, sky.select(base, false));
                when(color.writeAlpha()).thenReturn(true);
                assertSame(base, sky.select(base, false));
                when(color.blendFunction()).thenReturn(Optional.of(BlendFunction.OVERLAY));
                assertSame(base, sky.select(base, false));
                var shader = Identifier.withDefaultNamespace("core/position_tex");
                when(base.getShaders()).thenReturn(Map.of(ShaderType.FRAGMENT, shader));
                for (var format : List.of(GpuFormat.RGBA16_FLOAT, GpuFormat.RGBA32_FLOAT)) {
                    sky.format(format);
                    var moon = sky.select(base, false);
                    assertNotSame(base, moon);
                    assertSame(moon, sky.select(base, false));
                    assertNotSame(moon, sky.select(base, true));
                }
                assertTrue(variants.constructed().size() >= 2);
                pass.when(BloomPass::skyFailure).thenReturn(true);
                assertSame(base, sky.select(base, true));
            }
        }
    }

    @Test
    void particlesRequireTheRenderThreadAndFallBackOnCompilationFailure() {
        var base = mock(BloomItemPipeline.class);
        var color = mock(ColorTargetState.class);
        var id = Identifier.withDefaultNamespace("core/particle");
        try (var pass = mockStatic(BloomPass.class); var dark = mockStatic(BloomDark.class);
             var particles = mockStatic(BloomParticles.class); var render = mockStatic(RenderSystem.class);
             var variants = mockConstruction(BloomParticlePipeline.class)) {
            assertSame(base, BloomParticlePipeline.select(base, false));
            particles.when(BloomParticles::on).thenReturn(true);
            assertSame(base, BloomParticlePipeline.select(base, false));
            render.when(RenderSystem::isOnRenderThread).thenReturn(true);
            pass.when(BloomPass::format).thenReturn(GpuFormat.RGBA32_FLOAT);
            assertSame(base, BloomParticlePipeline.select(base, false));
            when(base.getColorTargetStates()).thenReturn(List.of(color));
            when(color.writeAlpha()).thenReturn(true);
            when(base.getShaders()).thenReturn(Map.of(ShaderType.FRAGMENT, id, ShaderType.VERTEX, id));
            assertSame(base, BloomParticlePipeline.select(base, false));
            assertEquals(1, variants.constructed().size());
            assertCalls(particles, () -> BloomParticles.failed(any(IllegalStateException.class)));
        }
    }
}
