package io.github.hiveko.presentationtweaks.bloom;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

import com.mojang.blaze3d.pipeline.PipelineBuilder;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.ShaderSource;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.device.DeviceInfo;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.frontend.shaders.SPIRVModule;
import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

/** Marks of see-through things with Improved Transparency. The game's shader compiler is real, the device is not. */
class SeeThroughMarksTest {
    @BeforeAll
    static void start() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @AfterEach
    void clear() { SeeThroughMarks.reloaded(); }

    private static List<RenderPipeline> marks() throws ReflectiveOperationException {
        var made = new ArrayList<RenderPipeline>();
        var item = SkyAttachments.framePipeline(Sheets.cutoutBlockItemSheet());
        for (int variant = 0; variant < BloomItemGlow.VARIANTS; variant++) {
            made.add(BloomItemPipeline.create(item, variant, null).seeThrough());
        }
        var frame = SkyAttachments.framePipeline(RenderTypes.entitySolidZOffsetForward(TextureAtlas.LOCATION_BLOCKS));
        made.add(BloomItemPipeline.create(frame, MarkShaders.FRAME, null).seeThrough());
        made.add(BloomItemPipeline.create(frame, MarkShaders.FRAME_DARK, null).seeThrough());
        var mob = SkyAttachments.framePipeline(RenderTypes.entityCutout(TextureAtlas.LOCATION_BLOCKS));
        for (boolean dark : new boolean[] {false, true}) {
            for (String cutout : List.of("", MarkShaders.PACK_CUTOUT)) {
                made.add(new BloomCreaturePipeline(mob, new MarkShaders.Rules(dark, dark, cutout, null)).seeThrough());
            }
            made.add(BloomParticlePipeline.seeThrough(dark));
        }
        return made;
    }

    @Test
    void marksWriteOnlyTheAlphaAndNeverTheDepth() throws ReflectiveOperationException {
        for (var mark : marks()) {
            assertEquals(1, mark.getColorTargetStates().size());
            assertEquals(ColorTargetState.WRITE_ALPHA, mark.getColorTargetStates().getFirst().writeMask());
            assertFalse(mark.getDepthStencilState().writeDepth());
            var blend = mark.getColorTargetStates().getFirst().blendFunction();
            assertEquals(mark instanceof BloomParticlePipeline, blend.isPresent());
            assertTrue(mark.getShaderDefines().flags().containsAll(List.of("PT_BLOOM_OIT", "OIT", "OIT_ACCUMULATE")));
        }
        var colour = new BloomCompositePipeline(RenderPipelines.OIT_COMPOSITE, false);
        var depth = new BloomCompositePipeline(RenderPipelines.OIT_COMPOSITE, true);
        assertEquals(RenderPipelines.OIT_COMPOSITE.getColorTargetStates(), colour.getColorTargetStates());
        assertFalse(colour.getDepthStencilState().writeDepth());
        assertEquals(ColorTargetState.WRITE_NONE, depth.getColorTargetStates().getFirst().writeMask());
        assertEquals(RenderPipelines.OIT_COMPOSITE.getDepthStencilState(), depth.getDepthStencilState());
        assertTrue(depth.getDepthStencilState().writeDepth());
    }

    /** Shader texts as the game loads them, with this mod's additions. */
    private static final class Sources implements ShaderSource {
        private final List<CachedIncludeSource> open = new ArrayList<>();

        private static String read(Identifier id) {
            String path = "assets/" + id.getNamespace() + "/shaders/" + id.getPath();
            // the mod's own files are not on the class path of these tests
            try (var in = id.getNamespace().equals("minecraft") ? SeeThroughMarksTest.class.getClassLoader().getResourceAsStream(path)
                    : Files.newInputStream(Path.of("platform/renderpearl/resources", path))) {
                return new String(in.readAllBytes(), StandardCharsets.UTF_8);
            } catch (IOException error) {
                throw new UncheckedIOException(error);
            }
        }

        @Override public String getShader(Identifier id, ShaderType type) {
            boolean vertex = type == ShaderType.VERTEX;
            String text = read(id.withSuffix(vertex ? ".vsh" : ".fsh"));
            return switch (id.toString()) {
                case "minecraft:core/particle" -> vertex ? BloomShaderSource.particleVertex(text) : BloomShaderSource.particleFragment(text);
                case "minecraft:core/item" -> vertex ? BloomShaderSource.itemVertex(text) : text;
                default -> text;
            };
        }

        @Override public CachedIncludeSource getInclude(Identifier id) {
            var made = CachedIncludeSource.create(id, read(id.withPrefix("include/")));
            open.add(made);
            return made;
        }

        @Override public void close() { open.forEach(CachedIncludeSource::close); }
    }

    @Test
    void everyMarkCompilesAndReadsOnlyWhatTheLastStepOffers() throws Exception {
        var all = new ArrayList<>(marks());
        all.add(new BloomCompositePipeline(RenderPipelines.OIT_COMPOSITE, false));
        all.add(new BloomCompositePipeline(RenderPipelines.OIT_COMPOSITE, true));
        // the marks of the ordinary route share the shader files
        all.add(BloomItemPipeline.create(SkyAttachments.framePipeline(Sheets.cutoutItemSheet()), 0, null));
        for (boolean zeroToOne : new boolean[] {true, false}) {
            for (boolean explicitDepth : new boolean[] {false, true}) {
                var info = mock(DeviceInfo.class, RETURNS_DEEP_STUBS);
                when(info.isZZeroToOne()).thenReturn(zeroToOne);
                when(info.hintsAndWorkarounds().isExplicitDepthRequired()).thenReturn(explicitDepth);
                var device = mock(GpuDevice.class);
                when(device.getDeviceInfo()).thenReturn(info);
                when(device.createSpvModule(any(), any(), any(), any())).thenAnswer(call -> new SPIRVModule(
                        call.getArgument(0), call.getArgument(1), call.getArgument(2), call.getArgument(3)));
                var pending = mock(CompiledRenderPipeline.Pending.class);
                when(device.compilePipeline(any())).thenReturn(pending);
                try (var builder = new PipelineBuilder(device); var sources = new Sources()) {
                    for (var pipeline : all) {
                        boolean last = pipeline.getShaderDefines().flags().contains("OIT");
                        var step = last ? RenderPassLayouts.OIT_COMPOSITE_SUBPASS : RenderPassLayouts.COLOR_DEPTH.subpass(0);
                        assertSame(pending, builder.compilePipeline(pipeline, step, sources), pipeline.getLocation().toString());
                    }
                }
                verify(device, times(all.size())).compilePipeline(any());
            }
        }
    }

    private static MockedStatic<RenderSystem> compiler() {
        return mockStatic(RenderSystem.class, call -> {
            if (!call.getMethod().getName().startsWith("getCompiledPipeline")) return RETURNS_DEFAULTS.answer(call);
            RenderPipeline asked = call.getArgument(0);
            var compiled = mock(CompiledRenderPipeline.class);
            when(compiled.toString()).thenReturn(asked.getLocation().getPath());
            return compiled;
        });
    }

    private static RenderPass pass(List<String> log) {
        var pass = mock(RenderPass.class);
        when(pass.activeSubpass()).thenReturn(RenderPassLayouts.OIT_COMPOSITE_SUBPASS);
        doAnswer(call -> log.add("set " + call.getArgument(0))).when(pass).setPipeline(any());
        doAnswer(call -> log.add("quads " + call.getArgument(0))).when(pass).drawIndexed(anyInt(), anyInt(), anyInt(), anyInt(), anyInt());
        return pass;
    }

    @Test
    void theLastStepIsTheGamesOwnUnlessAMarkWaits() {
        var log = new ArrayList<String>();
        var pass = pass(log);
        String base = RenderPipelines.OIT_COMPOSITE.getLocation().getPath();
        try (var bloom = mockStatic(BloomPass.class); var render = compiler()) {
            SeeThroughMarks.composite(pass, () -> log.add("triangle"));
            assertEquals(List.of("triangle"), log);
            log.clear();
            SeeThroughMarks.later(OitStage.DEPTH_BOUNDS, last -> log.add("unmarked frame"));
            SeeThroughMarks.composite(pass, () -> log.add("triangle"));
            assertEquals(List.of("triangle"), log);
            log.clear();

            bloom.when(BloomPass::marking).thenReturn(true);
            for (var stage : OitStage.values()) SeeThroughMarks.later(stage, last -> log.add("mark"));
            SeeThroughMarks.composite(pass, () -> log.add("triangle"));
            assertEquals(List.of("set " + base + "_pt_bloom_colour", "triangle", "mark",
                    "set " + base + "_pt_bloom_depth", "triangle"), log);
            log.clear();
            SeeThroughMarks.composite(pass, () -> log.add("triangle"));
            assertEquals(List.of("triangle"), log);

            SeeThroughMarks.later(OitStage.DEPTH_BOUNDS, last -> fail("left over from a frame that was not finished"));
            SeeThroughMarks.beginFrame();
            SeeThroughMarks.composite(pass, () -> { });
        }
    }

    @Test
    void aFailedLastStepFallsBackToTheGamesUntilAReload() {
        var log = new ArrayList<String>();
        var pass = pass(log);
        try (var bloom = mockStatic(BloomPass.class); var render = mockStatic(RenderSystem.class)) {
            bloom.when(BloomPass::marking).thenReturn(true);
            SeeThroughMarks.later(OitStage.DEPTH_BOUNDS, last -> fail("no pipeline, no mark"));
            SeeThroughMarks.composite(pass, () -> log.add("triangle"));
            assertEquals(List.of("triangle"), log);
        }
        try (var bloom = mockStatic(BloomPass.class); var render = compiler()) {
            bloom.when(BloomPass::marking).thenReturn(true);
            log.clear();
            SeeThroughMarks.later(OitStage.DEPTH_BOUNDS, last -> log.add("mark"));
            SeeThroughMarks.composite(pass, () -> log.add("triangle"));
            assertEquals(List.of("triangle"), log);
            SeeThroughMarks.reloaded();
            SeeThroughMarks.later(OitStage.DEPTH_BOUNDS, last -> log.add("mark"));
            SeeThroughMarks.composite(pass, () -> log.add("triangle"));
            assertTrue(log.contains("mark"));
        }
    }

    @Test
    void onlyMarkTypesWaitForTheLastStep() throws ReflectiveOperationException {
        var base = SkyAttachments.framePipeline(Sheets.cutoutItemSheet());
        var item = BloomItemPipeline.create(base, 0, null);
        var provider = new SeeThroughMarks.Provider(item);
        assertSame(item, provider.apply(null));
        for (var stage : OitStage.values()) assertNull(provider.apply(stage));
        assertNull(SeeThroughMarks.variant(stage -> base));
        assertSame(item.seeThrough(), SeeThroughMarks.variant(provider));
        var mob = new BloomCreaturePipeline(base, new MarkShaders.Rules(false, false, "", null));
        assertSame(mob.seeThrough(), SeeThroughMarks.variant(new SeeThroughMarks.Provider(mob)));
        assertFalse(SeeThroughMarks.pausesBloom(mock(Minecraft.class)));
    }

    /** What the game's particle draw and AsyncParticles' both do for each layer. */
    private static void layers(OitStage stage, RenderPass into) {
        var count = 0;
        for (var layer : List.of(SingleQuadParticle.Layer.TRANSLUCENT, BloomParticleLayer.GLOW, SingleQuadParticle.Layer.TRANSLUCENT)) {
            var pipeline = layer.pipelineProvider().apply(stage);
            into.setPipeline(RenderSystem.getCompiledPipeline(pipeline, into.activeSubpass()));
            into.drawIndexed(++count, 1, 0, 0, 0);
        }
    }

    @Test
    void theSecondParticleDrawReachesThePictureOnlyForTheGlowLayer() {
        var log = new ArrayList<String>();
        var pass = pass(log);
        try (var bloom = mockStatic(BloomPass.class); var particles = mockStatic(BloomParticles.class);
             var dark = mockStatic(BloomDark.class); var render = compiler()) {
            bloom.when(BloomPass::marking).thenReturn(true);
            for (boolean on : new boolean[] {false, true}) {
                particles.when(BloomParticles::on).thenReturn(on);
                for (var stage : OitStage.values()) {
                    log.clear();
                    SeeThroughMarks.particles(stage, pass, SeeThroughMarksTest::layers);
                    assertEquals(6, log.size());
                    assertFalse(log.toString().contains("pt_bloom"), log::toString);
                }
                log.clear();
                SeeThroughMarks.composite(pass, () -> log.add("triangle"));
                var marking = "set " + BloomParticlePipeline.seeThrough(false).getLocation().getPath();
                assertEquals(on, log.contains(marking));
                if (on) assertEquals(List.of(marking, "quads 2"), log.subList(2, 4));
                assertEquals(on ? 6 : 1, log.size());
            }
            // the layers left out ask for the stage before, the glow layer for the real one
            render.verify(() -> RenderSystem.getCompiledPipeline(BloomParticlePipeline.seeThrough(false), RenderPassLayouts.OIT_COMPOSITE_SUBPASS));
            render.verify(() -> RenderSystem.getCompiledPipeline(any(), eq(RenderPassLayouts.OIT_ACCUMULATE_SUBPASS)), times(2));
        }
    }

    @Test
    void aFailingParticleDrawLeavesTheRestOfTheStepAlone() {
        var log = new ArrayList<String>();
        var pass = pass(log);
        var error = new IllegalStateException("another mod's draw");
        try (var bloom = mockStatic(BloomPass.class); var particles = mockStatic(BloomParticles.class);
             var dark = mockStatic(BloomDark.class); var render = compiler()) {
            bloom.when(BloomPass::marking).thenReturn(true);
            particles.when(BloomParticles::on).thenReturn(true);
            SeeThroughMarks.particles(OitStage.DEPTH_BOUNDS, pass, (stage, into) -> {
                BloomParticleLayer.GLOW.pipelineProvider().apply(stage);
                into.pushDebugGroup(() -> "open");
                if (stage != OitStage.DEPTH_BOUNDS) throw error;
            });
            SeeThroughMarks.composite(pass, () -> log.add("triangle"));
            particles.verify(() -> BloomParticles.failed(error));
            verify(pass, times(1)).pushDebugGroup(any());
            assertEquals(2, log.stream().filter("triangle"::equals).count());
            assertFalse(SeeThroughMarks.glowNext());
        }
    }
}
