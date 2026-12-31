package io.github.hiveko.presentationtweaks.bloom;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import com.mojang.blaze3d.pipeline.PipelineBuilder;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.ShaderSource;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.device.DeviceInfo;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendOp;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.frontend.shaders.SPIRVModule;
import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import io.github.hiveko.presentationtweaks.mixin.bloom.BloomCompositeMixin;
import io.github.hiveko.presentationtweaks.mixin.bloom.BloomItemFeatureMixin;
import io.github.hiveko.presentationtweaks.mixin.bloom.RenderTypeAccessor;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.item.ItemStackRenderState.FoilType;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import org.joml.Vector3f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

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
            for (boolean glint : new boolean[] {false, true}) {
                made.add(BloomItemPipeline.create(item, variant, null).seeThrough(glint));
            }
        }
        var frame = SkyAttachments.framePipeline(RenderTypes.entitySolidZOffsetForward(TextureAtlas.LOCATION_BLOCKS));
        made.add(BloomItemPipeline.create(frame, MarkShaders.FRAME, null).seeThrough(false));
        made.add(BloomItemPipeline.create(frame, MarkShaders.FRAME_DARK, null).seeThrough(false));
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
            var blend = mark.getColorTargetStates().getFirst().blendFunction().orElseThrow().alpha();
            assertEquals(mark instanceof BloomParticlePipeline ? BlendOp.ADD : BlendOp.MIN, blend.op());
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
        assertSame(item.seeThrough(false), SeeThroughMarks.variant(provider));
        assertSame(item.seeThrough(true), SeeThroughMarks.variant(new SeeThroughMarks.Provider(item, true)));
        assertNotSame(item.seeThrough(false), item.seeThrough(true));
        var mob = new BloomCreaturePipeline(base, new MarkShaders.Rules(false, false, "", null));
        assertSame(mob.seeThrough(), SeeThroughMarks.variant(new SeeThroughMarks.Provider(mob)));
        assertSame(mob.seeThrough(), mob.seeThrough().seeThrough());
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
    void aNestedOrdinaryGroupDoesNotEraseTheOuterGlowRequest() {
        var log = new ArrayList<String>();
        var pass = pass(log);
        try (var bloom = mockStatic(BloomPass.class); var particles = mockStatic(BloomParticles.class);
             var dark = mockStatic(BloomDark.class); var render = compiler()) {
            bloom.when(BloomPass::marking).thenReturn(true);
            particles.when(BloomParticles::on).thenReturn(true);
            SeeThroughMarks.particles(OitStage.DEPTH_BOUNDS, pass, (stage, into) -> {
                if (stage == OitStage.DEPTH_BOUNDS) {
                    BloomParticleLayer.GLOW.pipelineProvider().apply(stage);
                    SeeThroughMarks.particles(stage, into, (nested, target) -> log.add("ordinary"));
                } else {
                    log.add("glow");
                }
            });
            SeeThroughMarks.composite(pass, () -> log.add("triangle"));
            String base = RenderPipelines.OIT_COMPOSITE.getLocation().getPath();
            assertEquals(List.of("ordinary", colourHalf(), "triangle", "glow", "set " + base + "_pt_bloom_depth", "triangle"), log);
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

    // ---- Marks that overlap

    private static final Path SHADERS = Path.of("platform/renderpearl/resources/assets/presentation-tweaks/shaders");
    private static final Pattern FADED = Pattern.compile("if \\(fragColor\\.a >= (-?[0-9.]+)\\) \\{\\s*discard;");
    private static final Pattern EMITS = Pattern.compile("c\\.a < (-?[0-9.]+) \\|\\| c\\.a > ([0-9.]+)");

    private static float number(Pattern pattern, int group, String file) throws IOException {
        var found = pattern.matcher(Files.readString(SHADERS.resolve(file)));
        assertTrue(found.find(), file);
        return Float.parseFloat(found.group(group));
    }

    /** One mark over the pixel: its strength, and how much light the see-through things in front let through. */
    private record Mark(RenderPipeline pipeline, float weight, float front) {
        /** The alpha behind this mark: its shader's last lines, then the blending of its own pipeline. */
        float over(float before, float faded) {
            boolean particle = pipeline instanceof BloomParticlePipeline;
            float written = particle ? (-8.0F * weight - 1.0F) * front : 1.0F + (-8.0F * weight - 1.0F) * front;
            if (!particle && written >= faded) return before;
            var blend = pipeline.getColorTargetStates().getFirst().blendFunction().orElse(null);
            if (blend == null) return written;
            assertEquals(BlendFactor.ONE, blend.alpha().sourceFactor());
            assertEquals(BlendFactor.ONE, blend.alpha().destFactor());
            return switch (blend.alpha().op()) {
                case ADD -> before + written;
                case MIN -> Math.min(before, written);
                default -> fail("not a blending of this mod: " + blend);
            };
        }
    }

    /** Hands the marks on in this order, as the first stage does, and draws the last step over one pixel. */
    private static float drawn(float before, float faded, List<Mark> marks) {
        var alpha = new float[] {before};
        try (var bloom = mockStatic(BloomPass.class); var particles = mockStatic(BloomParticles.class);
             var dark = mockStatic(BloomDark.class); var render = compiler()) {
            bloom.when(BloomPass::marking).thenReturn(true);
            particles.when(BloomParticles::on).thenReturn(true);
            var pass = pass(new ArrayList<>());
            for (var mark : marks) {
                if (mark.pipeline() instanceof BloomParticlePipeline) {
                    SeeThroughMarks.particles(OitStage.DEPTH_BOUNDS, pass, (stage, into) -> {
                        BloomParticleLayer.GLOW.pipelineProvider().apply(stage);
                        if (stage == OitStage.ACCUMULATE) alpha[0] = mark.over(alpha[0], faded);
                    });
                } else {
                    SeeThroughMarks.later(OitStage.DEPTH_BOUNDS, last -> alpha[0] = mark.over(alpha[0], faded));
                }
            }
            SeeThroughMarks.composite(pass, () -> { });
            particles.verify(() -> BloomParticles.failed(any()), never());
        }
        return alpha[0];
    }

    private static void inEveryOrder(List<Mark> marks, int from, Consumer<List<Mark>> check) {
        if (from == marks.size()) {
            check.accept(List.copyOf(marks));
            return;
        }
        for (int i = from; i < marks.size(); i++) {
            Collections.swap(marks, from, i);
            inEveryOrder(marks, from + 1, check);
            Collections.swap(marks, from, i);
        }
    }

    private static void overlap(float expected, float before, float faded, Mark... marks) {
        inEveryOrder(new ArrayList<>(List.of(marks)), 0,
                order -> assertEquals(expected, drawn(before, faded, order), 1.0e-4F, order::toString));
    }

    @Test
    void theStrongestMarkStaysWhateverIsHandedOnFirst() throws Exception {
        float faded = number(FADED, 1, "core/bloom_item_mark.fsh");
        assertEquals(faded, number(FADED, 1, "core/bloom_creature_mark.fsh"));
        assertEquals(number(EMITS, 1, "include/bloom_source.glsl"), faded, "what no longer emits must not be written");
        float lava = number(EMITS, 2, "include/bloom_source.glsl");
        var item = BloomItemPipeline.create(SkyAttachments.framePipeline(Sheets.cutoutItemSheet()), 0, null);
        var mob = new BloomCreaturePipeline(SkyAttachments.framePipeline(RenderTypes.entityCutout(TextureAtlas.LOCATION_BLOCKS)),
                new MarkShaders.Rules(false, false, "", null)).seeThrough();
        var particle = BloomParticlePipeline.seeThrough(false);
        for (var near : List.of(item.seeThrough(false), item.seeThrough(true), mob)) {
            for (var far : List.of(item.seeThrough(false), mob)) {
                // a face of 0.90 opacity leaves 0.10 of the light of what is behind it: the far mark ends at alpha 0.50
                overlap(-8.0F, 1.0F, faded, new Mark(near, 1.0F, 1.0F), new Mark(far, 0.5F, 0.1F));
                // both still emit: -2.0 in front, -3.5 behind it
                overlap(-3.5F, 1.0F, faded, new Mark(near, 0.25F, 1.0F), new Mark(far, 1.0F, 0.5F));
                // particles add to the stronger one: -2.0, then -5.0 at 0.80
                overlap(-6.0F, 1.0F, faded, new Mark(near, 0.25F, 1.0F), new Mark(far, 0.5F, 0.1F), new Mark(particle, 0.5F, 0.8F));
                overlap(-7.5F, 1.0F, faded, new Mark(near, 0.25F, 1.0F), new Mark(far, 1.0F, 0.5F), new Mark(particle, 0.5F, 0.8F));
            }
            // a faded mark takes nothing from what glows already: a torch behind it, lava, or no light at all
            overlap(-3.0F, -3.0F, faded, new Mark(near, 0.5F, 0.1F));
            overlap(256.0F, 256.0F, faded, new Mark(near, 0.5F, 0.1F), new Mark(mob, 0.25F, 0.2F));
            overlap(1.0F, 1.0F, faded, new Mark(near, 0.5F, 0.1F));
            // lava still reads as lava with particles in front of it
            overlap(252.0F, 256.0F, faded, new Mark(near, 0.5F, 0.1F), new Mark(particle, 0.5F, 0.8F));
            assertTrue(252.0F > lava);
        }
    }

    /** In both shaders and all their variants: the mark is written, faded, and only then dropped if it is too weak. */
    @Test
    void aMarkIsDroppedOnlyAfterItIsFaded() throws Exception {
        int seen = 0;
        for (var mark : marks()) {
            if (mark instanceof BloomParticlePipeline) continue;
            String name = mark.getLocation().toString();
            String file = mark instanceof BloomItemPipeline ? "core/bloom_item_mark.fsh" : "core/bloom_creature_mark.fsh";
            var defines = new HashSet<>(mark.getShaderDefines().flags());
            defines.addAll(mark.getShaderDefines().values().keySet());
            String text = Files.readString(SHADERS.resolve(file));
            var lines = main(text, defines);
            var colour = lines.stream().filter(line -> line.contains("fragColor")).toList();
            assertEquals(List.of("fragColor = vec4(0.0, 0.0, 0.0, -8.0 * min(weight, 8.0));",
                    "fragColor.a = mix(1.0, fragColor.a, front);",
                    "if (fragColor.a >= " + FADED.matcher(text).results().findFirst().orElseThrow().group(1) + ") {"), colour, name);
            int limit = lines.indexOf(colour.getLast());
            assertEquals("discard;", lines.get(limit + 1), name);
            assertEquals(limit + 1, lines.lastIndexOf("discard;"), name);
            int front = lines.indexOf(lines.stream().filter(line -> line.startsWith("float front = ")).findFirst().orElseThrow());
            assertTrue(front < lines.indexOf(colour.get(1)), name);
            // the ordinary marks have neither the fade nor the limit
            defines.remove("PT_BLOOM_OIT");
            assertEquals(1, main(text, defines).stream().filter(line -> line.contains("fragColor")).count(), name);
            seen++;
        }
        assertEquals(2 * BloomItemGlow.VARIANTS + 2 + 4, seen);
    }

    // ---- The hook of the last step

    /** In the game's method the last step's pipeline is asked for once, and only that step's draw comes after it. */
    @Test
    void theGameDrawsTheLastStepOnceAfterAskingForItsPipeline() throws IOException {
        var game = new ClassNode();
        try (var in = LevelRenderer.class.getResourceAsStream("LevelRenderer.class")) {
            new ClassReader(in.readAllBytes()).accept(game, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        var methods = game.methods.stream().filter(method -> method.name.equals("executeOit")).toList();
        assertEquals(1, methods.size());
        var found = new ArrayList<String>();
        for (var step : methods.getFirst().instructions) {
            if (step instanceof FieldInsnNode field && field.name.equals("OIT_COMPOSITE")) {
                assertEquals(Opcodes.GETSTATIC, field.getOpcode());
                assertEquals("net/minecraft/client/renderer/pipeline/RenderPipelines", field.owner);
                assertEquals("Lcom/mojang/blaze3d/pipeline/RenderPipeline;", field.desc);
                found.add("pipeline");
            } else if (step instanceof MethodInsnNode call && call.owner.equals("com/mojang/renderpearl/api/commands/RenderPass")
                    && call.name.equals("draw")) {
                assertEquals("(IIII)V", call.desc);
                found.add("draw");
            }
        }
        assertEquals(List.of("draw", "draw", "pipeline", "draw"), found);
    }

    @Test
    void onlyTheDrawAfterTheLastStepsPipelineTakesTheMarks() throws ReflectiveOperationException {
        var mixin = mock(BloomCompositeMixin.class);
        var asked = BloomCompositeMixin.class.getDeclaredMethod("pt$lastStep", RenderPipeline.class, LocalBooleanRef.class);
        var draw = BloomCompositeMixin.class.getDeclaredMethod("pt$marks", RenderPass.class, int.class, int.class, int.class,
                int.class, Operation.class, LocalBooleanRef.class);
        asked.setAccessible(true);
        draw.setAccessible(true);
        var log = new ArrayList<String>();
        var pass = pass(log);
        var last = new LocalBooleanRef() {
            private boolean value;
            @Override public boolean get() { return value; }
            @Override public void set(boolean to) { value = to; }
        };
        Operation<Void> triangle = arguments -> {
            assertArrayEquals(new Object[] {pass, 3, 1, 0, 0}, arguments);
            log.add("triangle");
            return null;
        };
        try (var marks = mockStatic(SeeThroughMarks.class)) {
            marks.when(() -> SeeThroughMarks.composite(any(), any())).thenAnswer(call -> {
                assertSame(pass, call.getArgument(0));
                log.add("last step");
                call.<Runnable>getArgument(1).run();
                return null;
            });
            for (int frame = 0; frame < 2; frame++) {
                log.clear();
                draw.invoke(mixin, pass, 3, 1, 0, 0, triangle, last);
                draw.invoke(mixin, pass, 3, 1, 0, 0, triangle, last);
                assertSame(RenderPipelines.OIT_COMPOSITE, asked.invoke(mixin, RenderPipelines.OIT_COMPOSITE, last));
                draw.invoke(mixin, pass, 3, 1, 0, 0, triangle, last);
                draw.invoke(mixin, pass, 3, 1, 0, 0, triangle, last);
                assertEquals(List.of("triangle", "triangle", "last step", "triangle", "triangle"), log);
            }
        }
    }

    // ---- The opacity of the face itself

    /** The lines of main() that are compiled with these defines. Only the plain forms these two shaders use there. */
    private static List<String> main(String text, Set<String> defines) {
        var kept = new ArrayList<String>();
        var open = new ArrayDeque<Boolean>();
        for (String line : text.substring(text.indexOf("void main()")).lines().map(String::strip).toList()) {
            if (line.startsWith("#ifdef ")) open.push(defines.contains(line.substring(7)));
            else if (line.startsWith("#ifndef ")) open.push(!defines.contains(line.substring(8)));
            else if (line.equals("#else")) open.push(!open.pop());
            else if (line.equals("#endif")) open.pop();
            else if (line.startsWith("#")) fail("a condition this test cannot read: " + line);
            else if (!open.contains(false)) kept.add(line);
        }
        assertTrue(open.isEmpty());
        return kept;
    }

    /** Works out a shader's own lines for an opacity, from the texture's alpha on. */
    private static float opacity(List<String> lines, String name, Map<String, Float> inputs) {
        float alpha = inputs.get("texel");
        for (String line : lines) {
            if (line.startsWith(name + " *= ")) {
                for (String factor : line.substring(name.length() + 4, line.length() - 1).split(" \\* ")) {
                    alpha *= inputs.get(factor.replace(".a", ""));
                }
            } else if (line.matches(name + "(\\.a)? = max\\(" + name + "(\\.a)?, GlintAlpha\\);")) {
                alpha = Math.max(alpha, inputs.get("GlintAlpha"));
            }
        }
        return alpha;
    }

    /** One pixel of the game's see-through pictures: addTransmittance, sampleAbsorbance and sampleTransmittance. */
    private static final class Bins {
        private final float[] bins = new float[Integer.parseInt(
                RenderPipelines.OIT_COMPOSITE.getShaderDefines().values().get("OIT_NUMBER_OF_DEPTH_BINS"))];

        private static float absorbance(float alpha) {
            return Math.clamp((float) -Math.log(Math.max(1.0F - alpha, 0.0001F)), 0.0F, 4.0F);
        }

        float depth(float inBins) { return inBins / (bins.length - 1); }

        void add(float alpha, float depth) {
            float place = depth * (bins.length - 1);
            int index = (int) Math.floor(place);
            bins[index] += absorbance(alpha) * (1.0F - (place - index));
            for (int i = index + 1; i < bins.length; i++) bins[i] += absorbance(alpha);
        }

        float front(float depth, float own) {
            if (bins[bins.length - 1] == 0.0F) return 1.0F;
            float place = depth * (bins.length - 1);
            int b = (int) Math.floor(place);
            float within = place - b;
            float sampleB = bins[b] - absorbance(own) * (1.0F - within);
            float sampleA = b >= 1 ? bins[b - 1] : 0.0F;
            return Math.clamp((float) Math.exp(-(sampleA + (sampleB - sampleA) * within)), 0.0001F, 1.0F);
        }
    }

    @Test
    void theFaceItselfIsTakenOutAsOpaqueAsTheGameDrewIt() throws Exception {
        var item = BloomItemPipeline.create(SkyAttachments.framePipeline(Sheets.cutoutItemSheet()), 0, null);
        String mine = Files.readString(SHADERS.resolve("core/bloom_item_mark.fsh"));
        String game = Sources.read(Identifier.withDefaultNamespace("core/item.fsh"));
        record Face(String name, boolean glint, float texel, float tint, float colour, float floor, float drawn) {}
        for (var face : List.of(
                new Face("plain", false, 0.90F, 1.0F, 1.0F, 0.75F, 0.90F),
                new Face("tint", false, 0.90F, 0.5F, 1.0F, 0.75F, 0.45F),
                new Face("tint and colour", false, 0.80F, 0.5F, 0.5F, 0.75F, 0.20F),
                new Face("glint above", true, 0.30F, 0.5F, 1.0F, 0.75F, 0.75F),
                new Face("glint below", true, 0.90F, 1.0F, 1.0F, 0.75F, 0.90F))) {
            var inputs = Map.of("texel", face.texel(), "vertexColor", face.tint(), "ColorModulator", face.colour(), "GlintAlpha", face.floor());
            float drawn = opacity(main(game, face.glint() ? Set.of("GLINT", "OIT_ALPHA_ONLY") : Set.of("OIT_ALPHA_ONLY")), "color", inputs);
            assertEquals(face.drawn(), drawn, 1.0e-6F, face.name() + ", the game's own shader");
            var defines = item.seeThrough(face.glint()).getShaderDefines();
            assertEquals(face.glint(), defines.flags().contains("PT_BLOOM_GLINT"));
            var lines = main(mine, defines.flags());
            assertTrue(lines.contains("float own = texel.a;"));
            assertTrue(lines.contains("float front = sampleTransmittance(normalizeDepth(gl_FragCoord.z), 1.0 - own);"));
            float own = opacity(lines, "own", inputs);
            assertEquals(drawn, own, 1.0e-6F, face.name());
            for (float within : new float[] {0.0F, 0.25F, 0.5F, 0.9F}) {
                var pane = new Bins();
                pane.add(0.5F, pane.depth(0.7F));
                var both = new Bins();
                both.add(0.5F, both.depth(0.7F));
                float depth = both.depth(3.0F + within);
                both.add(drawn, depth);
                assertEquals(pane.front(depth, 0.0F), both.front(depth, own), 1.0e-5F, face.name() + " at " + within);
                // the texture's alpha alone is not enough where the game changes it
                if (within == 0.5F && face.texel() != face.drawn()) {
                    assertNotEquals(pane.front(depth, 0.0F), both.front(depth, face.texel()), 0.01F, face.name());
                }
            }
        }
    }

    @Test
    void anItemsMarkIsHandedTheTintsAlphaAndTheGlint() throws Throwable {
        var faces = new ArrayList<BakedQuad>();
        for (int tint : new int[] {-1, 0, 1, 7}) {
            var material = mock(BakedQuad.MaterialInfo.class);
            when(material.isTinted()).thenReturn(tint != -1);
            when(material.tintIndex()).thenReturn(tint);
            faces.add(new BakedQuad(new Vector3f(), new Vector3f(1, 0, 0), new Vector3f(1, 1, 0), new Vector3f(0, 1, 0),
                    0L, 0L, 0L, 0L, Direction.NORTH, material));
        }
        var owner = BloomItemFeatureMixin.class;
        var marks = MethodHandles.privateLookupIn(owner, MethodHandles.lookup()).findVirtual(owner, "pt$marks",
                MethodType.methodType(void.class, ItemFeatureRenderer.Submit.class, CallbackInfo.class));
        var type = mock(RenderType.class);
        var glintType = mock(RenderType.class);
        for (var foil : FoilType.values()) {
            var submit = mock(ItemFeatureRenderer.Submit.class);
            when(submit.quads()).thenReturn(faces);
            when(submit.pose()).thenReturn(new PoseStack().last());
            when(submit.tintLayers()).thenReturn(new int[] {0x40123456, 0xFFFEDCBA});
            when(submit.foilType()).thenReturn(foil);
            var colours = new ArrayList<Integer>();
            var target = mock(VertexConsumer.class);
            doCallRealMethod().when(target).putBakedQuad(any(), any(), any());
            doAnswer(call -> colours.add(call.getArgument(3))).when(target).addVertex(anyFloat(), anyFloat(), anyFloat(),
                    anyInt(), anyFloat(), anyFloat(), anyInt(), anyInt(), anyFloat(), anyFloat(), anyFloat());
            var asked = new ArrayList<Object>();
            var renderer = mock(owner, call -> {
                if (call.getMethod().getReturnType() != VertexConsumer.class) return null;
                asked.add(call.getArgument(0));
                return target;
            });
            try (var glow = mockStatic(BloomItemGlow.class); var pipeline = mockStatic(BloomItemPipeline.class);
                 var setup = mockStatic(MarkSetup.class)) {
                glow.when(() -> BloomItemGlow.variant(submit, faces, null)).thenReturn(0);
                pipeline.when(() -> BloomItemPipeline.type(0, 0)).thenReturn(type);
                setup.when(() -> MarkSetup.glint(type)).thenReturn(glintType);
                marks.invoke(renderer, submit, null);
                glow.verify(() -> BloomItemGlow.failed(any()), never());
            }
            assertEquals(List.of(foil == FoilType.NONE ? type : glintType), asked, foil.name());
            var expected = new ArrayList<Integer>();
            for (int colour : new int[] {-1, 0x40FFFFFF, -1, -1}) expected.addAll(Collections.nCopies(4, colour));
            assertEquals(expected, colours, foil.name());
        }
    }

    @Test
    void theGlintsMarkTypeDiffersOnlyInTheLastStep() throws ReflectiveOperationException {
        var item = BloomItemPipeline.create(SkyAttachments.framePipeline(Sheets.cutoutItemSheet()), 0, null);
        var setups = new ArrayList<RenderSetup>();
        try (var factory = mockStatic(RenderTypeAccessor.class, call -> {
            setups.add(call.getArgument(1));
            return mock(RenderType.class, withSettings().extraInterfaces(BloomMarkType.class));
        })) {
            var type = MarkSetup.create("item", item, TextureAtlas.LOCATION_ITEMS);
            var glint = MarkSetup.glint(type);
            assertNotSame(type, glint);
            assertSame(glint, MarkSetup.glint(glint));
            for (var made : List.of(type, glint)) verify((BloomMarkType) (Object) made).presentationTweaks$markOnly();
        }
        assertEquals(2, setups.size());
        var lookup = MethodHandles.privateLookupIn(RenderSetup.class, MethodHandles.lookup());
        var field = lookup.findVarHandle(RenderSetup.class, "pipelineProvider", Function.class);
        for (int i = 0; i < 2; i++) {
            @SuppressWarnings("unchecked")
            var provider = (Function<OitStage, RenderPipeline>) (Function<?, ?>) field.get(setups.get(i));
            assertSame(item, provider.apply(null), "the ordinary passes");
            assertSame(item.seeThrough(i == 1), SeeThroughMarks.variant(provider));
        }
        assertFalse(item.getShaderDefines().flags().contains("PT_BLOOM_GLINT"));
    }

    // ---- Errors in the last step

    /** Two marks and a group of glowing particles wait; {@code first} is the first mark's draw. */
    private static void waiting(List<String> log, RenderPass pass, Runnable first) {
        SeeThroughMarks.later(OitStage.DEPTH_BOUNDS, last -> first.run());
        SeeThroughMarks.later(OitStage.DEPTH_BOUNDS, last -> log.add("second mark"));
        SeeThroughMarks.particles(OitStage.DEPTH_BOUNDS, pass, (stage, into) -> {
            BloomParticleLayer.GLOW.pipelineProvider().apply(stage);
            if (stage == OitStage.ACCUMULATE) log.add("particles");
        });
    }

    /** The error comes out as it was, nothing is drawn behind it, and the next last step is the game's own. */
    private static void stopsAt(List<String> expected, boolean compiles, BiConsumer<List<String>, RenderPass> setUp,
            Function<List<String>, Runnable> triangle, RuntimeException error) {
        var log = new ArrayList<String>();
        var pass = pass(log);
        try (var bloom = mockStatic(BloomPass.class); var particles = mockStatic(BloomParticles.class);
             var dark = mockStatic(BloomDark.class); var render = compiles ? compiler() : mockStatic(RenderSystem.class)) {
            bloom.when(BloomPass::marking).thenReturn(true);
            particles.when(BloomParticles::on).thenReturn(true);
            setUp.accept(log, pass);
            assertSame(error, assertThrows(RuntimeException.class, () -> SeeThroughMarks.composite(pass, triangle.apply(log))));
            assertEquals(expected, log);
        }
        // No beginFrame in between, and the pipelines are there now whatever happened before: a mark that still
        // waited would be drawn.
        log.clear();
        try (var bloom = mockStatic(BloomPass.class); var particles = mockStatic(BloomParticles.class);
             var dark = mockStatic(BloomDark.class); var render = compiler()) {
            bloom.when(BloomPass::marking).thenReturn(true);
            particles.when(BloomParticles::on).thenReturn(true);
            SeeThroughMarks.composite(pass, () -> log.add("triangle"));
            assertEquals(List.of("triangle"), log);
        }
    }

    private static String colourHalf() { return "set " + RenderPipelines.OIT_COMPOSITE.getLocation().getPath() + "_pt_bloom_colour"; }

    @Test
    void anErrorInTheFirstTriangleDropsTheWaitingMarks() {
        var error = new IllegalStateException("first triangle");
        stopsAt(List.of(colourHalf()), true, (log, pass) -> waiting(log, pass, () -> log.add("first mark")),
                log -> () -> { throw error; }, error);
    }

    @Test
    void anErrorInAWaitingMarkDropsTheOthersAndTheSecondTriangle() {
        var error = new IllegalStateException("waiting mark");
        stopsAt(List.of(colourHalf(), "triangle"), true, (log, pass) -> waiting(log, pass, () -> { throw error; }),
                log -> () -> log.add("triangle"), error);
    }

    @Test
    void anErrorInTheGamesOwnDrawDropsTheMarksTooWhenThePipelinesAreMissing() {
        var error = new IllegalStateException("the game's draw");
        stopsAt(List.of(), false, (log, pass) -> waiting(log, pass, () -> log.add("first mark")),
                log -> () -> { throw error; }, error);
    }
}
