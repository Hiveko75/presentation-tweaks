package io.github.hiveko.presentationtweaks.bloom;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import net.caffeinemc.mods.sodium.client.render.chunk.terrain.material.Material;
import net.caffeinemc.mods.sodium.client.render.model.MutableQuadViewImpl;
import net.caffeinemc.mods.sodium.client.world.LevelSlice;
import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SculkSensorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SculkSensorPhase;

import com.mojang.renderpearl.api.pipeline.ShaderType;
import io.github.hiveko.presentationtweaks.mixin.bloom.BloomQuadMixin;
import io.github.hiveko.presentationtweaks.mixin.bloom.BloomShaderSourceMixin;
import io.github.hiveko.presentationtweaks.mixin.bloom.CelestialBodyMixin;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.material.DefaultMaterials;
import net.caffeinemc.mods.sodium.client.render.texture.SpriteFinderCache;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.fabricmc.loader.api.FabricLoader;
import java.lang.invoke.MethodHandles;
import java.nio.file.Files;
import java.nio.file.Path;
import io.github.hiveko.presentationtweaks.mixin.bloom.BloomSpriteContentsMixin;
import io.github.hiveko.presentationtweaks.mixin.bloom.BloomFluidMixin;
import io.github.hiveko.presentationtweaks.skyfade.mixin.ShaderManagerConfigsMixin;
import io.github.hiveko.presentationtweaks.skyfade.SkyFade;
import io.github.hiveko.presentationtweaks.skyfade.ShaderPatch;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.Transparency;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.builder.ChunkMeshBufferBuilder;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexEncoder;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.material.FluidState;
import java.lang.invoke.MethodType;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

class ShaderHooksTest {
    private static final Path INCLUDES = Path.of("platform/renderpearl/resources/assets/presentation-tweaks/shaders/include");
    private static final Path RESOLVE = INCLUDES.resolve("fxaa_resolve.glsl");

    @Test
    void patchesOnlySodiumOpaqueFragments() throws Throwable {
        var owner = ShaderManagerConfigsMixin.class;
        var patch = MethodHandles.privateLookupIn(owner, MethodHandles.lookup())
                .findVirtual(owner, "skyFade$patchTerrainShader", MethodType.methodType(String.class, String.class,
                        Identifier.class, ShaderType.class)).bindTo(new ShaderManagerConfigsMixin() {});
        var id = Identifier.parse("sodium:blocks/block_layer_opaque");
        var fragment = ShaderType.FRAGMENT;
        var addon = SkyFade.vanillaFog() ? Class.forName("io.github.hiveko.presentationtweaks.skyfade.VanillaFogAddon")
                : ShaderPatch.class;
        try (var source = mockStatic(addon, call -> "patched")) {
            assertNull(patch.invoke(null, id, fragment));
            assertEquals("base", patch.invoke("base", id, ShaderType.VERTEX));
            assertEquals("base", patch.invoke("base", Identifier.parse("test:block_layer_opaque"), fragment));
            assertEquals("base", patch.invoke("base", Identifier.parse("sodium:block_layer_translucent"), fragment));
            assertEquals("patched", patch.invoke("base", id, fragment));
        }
    }

    @Test
    void scansOnlyTranslucentCopiesAndSkipsUnreadablePixels() throws Throwable {
        var owner = BloomSpriteContentsMixin.class;
        var lookup = MethodHandles.privateLookupIn(owner, MethodHandles.lookup());
        var classify = lookup.findVirtual(owner, "presentationTweaks$classify",
                MethodType.methodType(void.class, CallbackInfo.class));
        var opacity = lookup.findVarHandle(owner, "transparency", Transparency.class);
        var contents = lookup.findVarHandle(owner, "originalImage", NativeImage.class);
        var transparent = mock(Transparency.class);
        var image = mock(NativeImage.class);
        when(image.getPixelsABGR()).thenReturn(new int[]{0xfc123456}).thenThrow(new IllegalStateException());
        when(transparent.hasTranslucent()).thenReturn(false, true);
        for (int i = 0; i < 5; i++) {
            var sprite = new BloomSpriteContentsMixin() {};
            if (i > 0) opacity.set(sprite, transparent);
            if (i != 2) contents.set(sprite, image);
            classify.invoke(sprite, null);
            classify.invoke(sprite, null);
            assertEquals(i == 3, sprite.presentationTweaks$nearlyOpaque());
        }
        verify(image, times(2)).getPixelsABGR();
    }

    @Test
    void lavaTagsPreserveAllMaterialBitsAndTranslucentFluidsUseTheOriginal() throws Throwable {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var owner = BloomFluidMixin.class;
        var lookup = MethodHandles.privateLookupIn(owner, MethodHandles.lookup());
        var renderer = new BloomFluidMixin() {};
        var select = lookup.findVirtual(owner, "pt$fluid", MethodType.methodType(void.class,
                CallbackInfo.class, FluidState.class)).bindTo(renderer);
        var mark = lookup.findVirtual(owner, "pt$markLava", MethodType.methodType(void.class,
                ChunkMeshBufferBuilder.class, ChunkVertexEncoder.Vertex[].class, Material.class,
                Operation.class)).bindTo(renderer);
        var fluid = mock(FluidState.class);
        var buffer = mock(ChunkMeshBufferBuilder.class);
        var material = mock(Material.class);
        var vertices = new ChunkVertexEncoder.Vertex[4];
        var calls = new java.util.concurrent.atomic.AtomicInteger();
        Operation<Void> original = args -> {
            calls.incrementAndGet();
            return null;
        };
        when(material.bits()).thenReturn(3);
        when(fluid.is(FluidTags.LAVA)).thenReturn(false, true);
        try (var pass = mockStatic(BloomPass.class)) {
            pass.when(BloomPass::meshTagging).thenReturn(false, true);
            for (int i = 0; i < 3; i++) {
                select.invoke(null, fluid);
                mark.invoke(buffer, vertices, material, original);
            }
            when(material.isTranslucent()).thenReturn(true);
            mark.invoke(buffer, vertices, material, original);
            assertEquals(3, calls.get());
            verify(buffer).push(vertices, 0xc3);
        }
    }

    @Test
    void distinguishesTorchFacesPackSpritesAndGameEmissionWithoutChangingOtherMaterialBits() throws Throwable {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var lookup = MethodHandles.privateLookupIn(BloomQuadMixin.class, MethodHandles.lookup());
        var emitter = lookup.findVirtual(BloomQuadMixin.class, "pt$emitter", MethodType.methodType(void.class,
                BlockStateModel.class, BlockState.class, BlockPos.class, BlockPos.class, CallbackInfo.class));
        var mark = lookup.findVirtual(BloomQuadMixin.class, "pt$markEmission", MethodType.methodType(int.class,
                int.class, MutableQuadViewImpl.class, Material.class, TextureAtlasSprite.class));
        var opaque = lookup.findStatic(BloomQuadMixin.class, "pt$opaqueVertices",
                MethodType.methodType(boolean.class, MutableQuadViewImpl.class));
        var emissive = lookup.findStatic(BloomQuadMixin.class, "pt$gameEmissive",
                MethodType.methodType(boolean.class, TextureAtlasSprite.class));
        var renderer = mock(BloomQuadMixin.class);
        var quad = mock(MutableQuadViewImpl.class);
        var material = mock(Material.class);
        var sprite = mock(TextureAtlasSprite.class, RETURNS_DEEP_STUBS);
        var torch = Blocks.TORCH.defaultBlockState();
        assertFalse((boolean) opaque.invoke(quad));
        when(quad.baseColor(anyInt())).thenReturn(-1);
        assertTrue((boolean) opaque.invoke(quad));
        assertFalse((boolean) emissive.invoke(null));
        for (String id : new String[]{"block/firefly_bush_emissive", "block/open_eyeblossom_emissive"}) {
            when(sprite.contents().name()).thenReturn(Identifier.withDefaultNamespace(id));
            assertTrue((boolean) emissive.invoke(sprite));
        }
        try (var pass = mockStatic(BloomPass.class)) {
            emitter.invoke(renderer, null, torch, null, null, null);
            assertEquals(5, (int) mark.invoke(renderer, 5, quad, material, sprite));
            pass.when(BloomPass::meshTagging).thenReturn(true);
            emitter.invoke(renderer, null, torch, null, null, null);
            assertEquals(0x65, (int) mark.invoke(renderer, 5, quad, material, sprite));
            when(material.isTranslucent()).thenReturn(true, false);
            assertEquals(5, (int) mark.invoke(renderer, 5, quad, material, sprite));
            emitter.invoke(renderer, null, Blocks.GLOWSTONE.defaultBlockState(), null, null, null);
            assertEquals(5, (int) mark.invoke(renderer, 5, quad, material, null));
            when(sprite.contents().name()).thenReturn(Identifier.parse("other:block/glowstone"));
            assertFalse((boolean) emissive.invoke(sprite));
            assertEquals(5, (int) mark.invoke(renderer, 5, quad, material, sprite));
            when(sprite.contents().name()).thenReturn(Identifier.withDefaultNamespace("block/glowstone"));
            assertFalse((boolean) emissive.invoke(sprite));
            assertEquals(0x45, (int) mark.invoke(renderer, 5, quad, material, sprite));
            emitter.invoke(renderer, null, Blocks.STONE.defaultBlockState(), null, null, null);
            assertEquals(5, (int) mark.invoke(renderer, 5, quad, material, sprite));
        }
    }

    @Test
    void onlyNearlyOpaqueSpritesWithAtLeastOnePartialTexelQualify() {
        assertFalse(BloomSprites.nearlyOpaque(new int[]{0, -1}));
        assertFalse(BloomSprites.nearlyOpaque(new int[]{0xf8000000, 0xf7000000}));
        assertTrue(BloomSprites.nearlyOpaque(new int[]{0, 0xf8000000, -1}));
    }

    @Test
    void routesOnlyKnownShadersAndWithdrawsUnsupportedReplacements() throws Throwable {
        var owner = new BloomShaderSourceMixin() {};
        var lookup = MethodHandles.privateLookupIn(BloomShaderSourceMixin.class, MethodHandles.lookup());
        var patch = lookup.findVirtual(BloomShaderSourceMixin.class, "pt$source",
                MethodType.methodType(String.class, String.class, Identifier.class, ShaderType.class)).bindTo(owner);
        var item = Identifier.withDefaultNamespace("core/item");
        var particle = Identifier.withDefaultNamespace("core/particle");
        var terrain = Identifier.fromNamespaceAndPath("sodium", "blocks/block_layer_opaque");
        var other = Identifier.fromNamespaceAndPath("sodium", "core/particle");
        var vertex = ShaderType.VERTEX;
        var fragment = ShaderType.FRAGMENT;
        String itemSource = "layout(location = 5) out vec2 texCoord0;\nlightMapColor = sample_lightmap(Sampler2, UV2);";
        String particleSource = "layout(location = 3) out vec4 vertexColor;\nvertexColor = Color * sample_lightmap(Sampler2, UV2);";
        String particleOutput = "layout(location = 3) in vec4 vertexColor;\nfragColor = calculateFinalColor(color);";
        BloomShaderGate.candidate(owner);
        BloomShaderGate.installed();
        assertSame(itemSource, patch.invoke(itemSource, item, fragment));
        assertNull(patch.invoke(null, terrain, vertex));
        assertNull(patch.invoke(null, item, vertex));
        assertFalse(BloomShaderGate.itemVertex());
        assertEquals(BloomShaderSource.itemVertex(itemSource), patch.invoke(itemSource, item, vertex));
        assertTrue(BloomShaderGate.itemVertex());
        assertSame(particleSource, patch.invoke(particleSource, other, vertex));
        assertEquals(BloomShaderSource.particleVertex(particleSource), patch.invoke(particleSource, particle, vertex));
        assertFalse(BloomShaderGate.particles());
        assertEquals(BloomShaderSource.particleFragment(particleOutput), patch.invoke(particleOutput, particle, fragment));
        assertTrue(BloomShaderGate.particles());
        assertEquals("modified", patch.invoke("modified", particle, vertex));
        assertFalse(BloomShaderGate.particles());
        String vs = "layout(location = 1) out vec2 v_TexCoord;\n_vert_init();";
        String fs = "layout(location = 1) in vec2 v_TexCoord;\nfragColor = calculateFinalColor(color);";
        assertEquals(BloomShaderSource.vertex(vs), patch.invoke(vs, terrain, vertex));
        assertEquals(BloomShaderSource.fragment(fs), patch.invoke(fs, terrain, fragment));
    }

    @Test
    void flashDoesNotInheritTheMoonMark() throws Throwable {
        var owner = new CelestialBodyMixin() {};
        var lookup = MethodHandles.privateLookupIn(CelestialBodyMixin.class, MethodHandles.lookup());
        var signature = MethodType.methodType(void.class, CallbackInfo.class);
        lookup.findVirtual(CelestialBodyMixin.class, "pt$sun", signature).invoke(owner, null);
        assertEquals(CelestialMark.SUN, CelestialMark.take());
        lookup.findVirtual(CelestialBodyMixin.class, "pt$moon", signature).invoke(owner, null);
        lookup.findVirtual(CelestialBodyMixin.class, "pt$flash", signature).invoke(owner, null);
        assertEquals(CelestialMark.NONE, CelestialMark.take());
    }

    @Test
    void translucentTorchesAndPackedSkyLightRespectSpriteOpacityAndPackSettings() throws Throwable {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var owner = BloomQuadMixin.class;
        var lookup = MethodHandles.privateLookupIn(owner, MethodHandles.lookup());
        var renderer = mock(BloomQuadMixin.class);
        var layer = lookup.findVirtual(owner, "pt$torchLayer",
                MethodType.methodType(Material.class, Material.class, MutableQuadViewImpl.class)).bindTo(renderer);
        var mark = lookup.findVirtual(owner, "pt$markEmission", MethodType.methodType(int.class,
                int.class, MutableQuadViewImpl.class, Material.class, TextureAtlasSprite.class)).bindTo(renderer);
        var torch = lookup.findVarHandle(owner, "pt$torch", boolean.class);
        var light = owner.getSuperclass().getDeclaredField("quadLightData");
        light.setAccessible(true);
        var data = light.getType().getDeclaredConstructor().newInstance();
        light.set(renderer, data);
        int[] values = (int[]) light.getType().getField("lm").get(data);
        values[2] = 14 << 20;
        var quad = mock(MutableQuadViewImpl.class);
        var material = mock(Material.class);
        var cutout = mock(Material.class);
        var sprite = mock(TextureAtlasSprite.class, RETURNS_DEEP_STUBS);
        var loader = mock(FabricLoader.class);
        try (var fabric = mockStatic(FabricLoader.class)) {
            fabric.when(FabricLoader::getInstance).thenReturn(loader);
            try (var pass = mockStatic(BloomPass.class); var settings = mockStatic(BloomSettings.class);
                 var atlas = mockStatic(SpriteFinderCache.class); var sprites = mockStatic(BloomSprites.class);
                 var defaults = mockStatic(DefaultMaterials.class)) {
                pass.when(BloomPass::meshTagging).thenReturn(true);
                defaults.when(() -> DefaultMaterials.forChunkLayer(ChunkSectionLayer.CUTOUT)).thenReturn(cutout);
                assertSame(material, layer.invoke(material, quad));
                torch.set(renderer, true);
                assertSame(material, layer.invoke(material, quad));
                when(material.isTranslucent()).thenReturn(true);
                assertSame(material, layer.invoke(material, quad));
                when(quad.baseColor(anyInt())).thenReturn(-1);
                assertSame(material, layer.invoke(material, quad));
                when(quad.sprite(any())).thenReturn(sprite);
                assertSame(material, layer.invoke(material, quad));
                var contents = sprite.contents();
                sprites.when(() -> BloomSprites.nearlyOpaque(contents)).thenReturn(true);
                assertSame(cutout, layer.invoke(material, quad));
                torch.set(renderer, false);
                lookup.findVarHandle(owner, "pt$tagBlock", boolean.class).set(renderer, true);
                when(material.isTranslucent()).thenReturn(false);
                when(quad.emissive()).thenReturn(true);
                when(contents.name()).thenReturn(Identifier.parse("test:stone"));
                assertEquals(5, (int) mark.invoke(5, quad, material, sprite));
                when(contents.name()).thenReturn(Identifier.withDefaultNamespace("block/firefly_bush_emissive"));
                assertEquals(0x9d, (int) mark.invoke(5, quad, material, sprite));
                settings.when(BloomSettings::packTextures).thenReturn(true);
                assertEquals(0x9d, (int) mark.invoke(5, quad, material, null));
            }
        }
    }

    @Test
    void distantLineReducesOverlapOnBothAxesUsingTheExistingFourNeighbours() throws java.io.IOException {
        String source = Files.readString(INCLUDES.resolve("bloom_source.glsl"));
        String resolve = Files.readString(RESOLVE);
        assertEquals(1, source.lines().filter(line -> line.contains("texelFetch(DepthSampler")).count());
        assertTrue(source.contains("if (z <= 0.0 || z >= 1.0) return 0.0;"));
        assertEquals(5, resolve.split("farEnergy\\(", -1).length - 1); // definition and four calls
        assertEquals(5, resolve.split("texelFetch\\(InSampler,", -1).length - 1); // centre and four neighbours
        assertTrue(resolve.contains("vertical = farEnergy(cn, pn, size) + farEnergy(cs, ps, size)"));
        assertTrue(resolve.contains("horizontal = farEnergy(cw, pw, size) + farEnergy(ce, pe, size)"));
        assertTrue(resolve.contains("farLight(texelFetch(InSampler, p, 0), p, size, vertical, horizontal)"));
    }

    @Test
    void distantBloomEquationsMatchTheNumericReference() throws java.io.IOException {
        String resolve = Files.readString(RESOLVE);
        // The CPU reference reads the coefficients but cannot see a changed operator or an extra reduction.
        // Compare contiguous statements so insertions also require a review of the reference.
        assertShaderSection(resolve, "vec4 farEnergy(", "vec3 withBloom(", """
                vec4 farEnergy(vec4 src, ivec2 p, ivec2 size) {
                    if (!isSource(src)) return vec4(0.0);
                    float d = viewDistance(p, size);
                    float farWeight = 1.0 - nearWeightAt(d);
                    return vec4(energy(src) * (1.0 + farRamp(d) * BloomParams.x), min(sourceWeight(src), 1.0)) * farWeight;
                }
                void farLight(vec4 src, ivec2 p, ivec2 size, vec4 vertical, vec4 horizontal) {
                    ptFarHalo = vertical.rgb + horizontal.rgb;
                    ptFarSelf = 0.0;
                    if (!isSource(src)) return;
                    float visibility = min(sourceWeight(src), 1.0);
                    float overlap = min(1.0, min(vertical.a, horizontal.a)) * visibility;
                    ptFarHalo *= 1.0 - 0.5 * overlap;
                    ptFarSelf = visibility * farRamp(viewDistance(p, size)) * BloomParams.x * (1.0 - 0.75 * overlap);
                }
                """);
        // Catch an extra attenuation outside farLight, before the final composition.
        assertEquals(5, resolve.split("\\bptFarHalo\\b", -1).length - 1);
        assertShaderSection(resolve, "glow += ptFarHalo", "#endif", """
                glow += ptFarHalo * 0.15;
                glow *= BloomParams.x;
                float top = max(glow.r, max(glow.g, glow.b));
                if (top > 1e-5) glow *= 0.75 * (1.0 - exp(-top / 0.75)) / top;
                vec3 base = sharp * (1.0 + ptFarSelf);
                return base + glow * (1.0 - clamp(base, 0.0, 1.0));
                }
                """);
    }

    private static void assertShaderSection(String source, String first, String after, String expected) {
        int start = source.indexOf(first);
        assertTrue(start >= 0, first);
        int end = source.indexOf(after, start);
        assertTrue(end > start, after);
        assertEquals(statements(expected), statements(source.substring(start, end)), first);
    }

    private static List<String> statements(String shader) {
        return shader.lines().map(String::strip)
                .filter(line -> !line.isEmpty() && !line.startsWith("//")).toList();
    }

    @Test
    void distantBloomKeepsDotsAndLimitsTheJumpWhenAStripWidens() throws java.io.IOException {
        var rule = FarLight.read(Files.readString(RESOLVE));
        double tolerance = 0.00001;
        assertEquals(1.394189, rule.total("#"), tolerance);
        assertEquals(3.454587, rule.total("##", "##"), tolerance);

        String[] narrow = {"#", "#", "#", "#", "#", "#"};
        String[] wide = {"##", "##", "##", "##", "##", "##"};
        assertEquals(7.245069, rule.total(narrow), tolerance);
        assertEquals(9.564094, rule.total(wide), tolerance);
        assertEquals(0.922674, rule.pixel(narrow, 0, 2), tolerance);
        assertEquals(0.640141, rule.pixel(wide, 0, 2), tolerance);

        String[] square = new String[8];
        java.util.Arrays.fill(square, "########");
        assertEquals(45.604308, rule.total(square), tolerance);
        assertEquals(0.616552, rule.pixel(square, 0, 0), tolerance);
        assertTrue(rule.pixel(square, 0, 0) < rule.pixel(square, 0, 1));

        // Two positions of a slanted strip. A bend has neighbours on both axes, a straight segment does not.
        String[] slant = {"#..", "##.", ".#.", ".#.", ".##", "..#"};
        assertEquals(8.278710, rule.total(slant), tolerance);
        assertEquals(8.605185, rule.total("##.", ".#.", ".#.", ".##", "..#", "..#"), tolerance);
        assertEquals(0.616552, rule.pixel(slant, 1, 1), tolerance);
        assertEquals(0.922674, rule.pixel(slant, 1, 2), tolerance);
    }

    // CPU reference for farLight and withBloom, using the shader's coefficients. One channel at 0.45
    // on black, full strength and distance ramp, no FXAA or wide glow. Include the one-pixel outer halo.
    private record FarLight(double haloReduction, double selfReduction, double haloGain) {
        static FarLight read(String shader) {
            return new FarLight(factor(shader, "ptFarHalo *= 1.0 - ", " * overlap;"),
                    factor(shader, "BloomParams.x * (1.0 - ", " * overlap)"),
                    factor(shader, "glow += ptFarHalo * ", ";"));
        }

        private static double factor(String shader, String prefix, String suffix) {
            int start = shader.indexOf(prefix);
            assertTrue(start >= 0, prefix);
            start += prefix.length();
            return Double.parseDouble(shader.substring(start, shader.indexOf(suffix, start)));
        }

        double total(String... rows) {
            double sum = 0;
            for (int y = -1; y <= rows.length; y++) {
                for (int x = -1; x <= rows[0].length(); x++) sum += pixel(rows, x, y);
            }
            return sum;
        }

        double pixel(String[] rows, int x, int y) {
            int centre = mark(rows, x, y);
            int vertical = mark(rows, x, y - 1) + mark(rows, x, y + 1);
            int horizontal = mark(rows, x - 1, y) + mark(rows, x + 1, y);
            int overlap = Math.min(centre, Math.min(vertical, horizontal));
            double base = 0.45 * centre * (2.0 - selfReduction * overlap);
            double halo = 0.90 * (vertical + horizontal) * haloGain * (1.0 - haloReduction * overlap);
            return base + 0.75 * (1.0 - Math.exp(-halo / 0.75)) * (1.0 - base);
        }

        private static int mark(String[] rows, int x, int y) {
            return y >= 0 && y < rows.length && x >= 0 && x < rows[y].length() && rows[y].charAt(x) == '#' ? 1 : 0;
        }
    }

    @Test
    void frameUsesEntityInputsAndSkipsTheItemBrightnessCutoff() throws java.io.IOException {
        var core = Path.of("platform/renderpearl/resources/assets/presentation-tweaks/shaders/core");
        String fragment = Files.readString(core.resolve("bloom_item_mark.fsh")).replace("\r\n", "\n");
        assertTrue(fragment.contains("#ifdef PT_BLOOM_FRAME\nlayout(location = 6) in vec2 texCoord0;"));
        assertTrue(fragment.contains("layout(location = 4) in vec4 lightMapColor;"));
        assertTrue(fragment.contains("if (texel.a < 0.1)"));
        assertTrue(fragment.contains("float weight = PT_BLOOM_ITEM_GAIN;\n#ifndef PT_BLOOM_FRAME\n"
                + "    weight *= smoothstep(PT_BLOOM_ITEM_LOW, PT_BLOOM_ITEM_HIGH,"));
        assertTrue(fragment.contains("weight *= 1.0 - total_fog_value("));
        assertTrue(fragment.contains("weight *= 1.0 - smoothstep(0.60, 0.92, ambient);"));
    }

    @Test
    void magmaReadsOutsideEachFaceEvenWhenAnOverlayIsFullBright() throws Throwable {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var owner = BloomQuadMixin.class;
        var lookup = MethodHandles.privateLookupIn(owner, MethodHandles.lookup());
        var renderer = mock(BloomQuadMixin.class);
        var emitter = lookup.findVirtual(owner, "pt$emitter", MethodType.methodType(void.class,
                BlockStateModel.class, BlockState.class, BlockPos.class, BlockPos.class, CallbackInfo.class));
        var mark = lookup.findVirtual(owner, "pt$markEmission", MethodType.methodType(int.class,
                int.class, MutableQuadViewImpl.class, Material.class, TextureAtlasSprite.class)).bindTo(renderer);
        var slice = mock(LevelSlice.class);
        var pos = new BlockPos(4, -12, 8);
        lookup.findVarHandle(owner, "slice", LevelSlice.class).set(renderer, slice);
        lookup.findVarHandle(owner, "pos", BlockPos.class).set(renderer, pos);
        when(slice.getBrightness(LightLayer.SKY, pos.above())).thenReturn(15);
        when(slice.getBrightness(LightLayer.SKY, pos.east())).thenReturn(5);
        var quad = mock(MutableQuadViewImpl.class);
        var material = mock(Material.class);
        var sprite = mock(TextureAtlasSprite.class, RETURNS_DEEP_STUBS);
        when(sprite.contents().name()).thenReturn(Identifier.withDefaultNamespace("block/magma"));
        try (var pass = mockStatic(BloomPass.class); var settings = mockStatic(BloomSettings.class)) {
            pass.when(BloomPass::meshTagging).thenReturn(true);
            emitter.invoke(renderer, null, Blocks.MAGMA_BLOCK.defaultBlockState(), pos, null, null);
            when(quad.getCullFace()).thenReturn(Direction.DOWN, Direction.UP, null);
            assertEquals(0xe5, (int) mark.invoke(5, quad, material, sprite));
            assertEquals(0xfd, (int) mark.invoke(5, quad, material, sprite));
            when(quad.getNominalFace()).thenReturn(Direction.EAST);
            when(quad.emissive()).thenReturn(true);
            assertEquals(0x8d, (int) mark.invoke(5, quad, material, sprite));
            when(quad.emissive()).thenReturn(false);
            emitter.invoke(renderer, null, Blocks.JACK_O_LANTERN.defaultBlockState(), pos, null, null);
            when(sprite.contents().name()).thenReturn(Identifier.withDefaultNamespace("block/jack_o_lantern"));
            assertEquals(0x25, (int) mark.invoke(5, quad, material, sprite));

            // An active sculk sensor asks for full brightness too. Its real place decides, with a pack's overlay.
            var sensor = Blocks.CALIBRATED_SCULK_SENSOR.defaultBlockState();
            assertFalse(sensor.emissiveRendering());
            sensor = sensor.setValue(SculkSensorBlock.PHASE, SculkSensorPhase.ACTIVE);
            emitter.invoke(renderer, null, sensor, pos, null, null);
            when(quad.emissive()).thenReturn(true);
            settings.when(BloomSettings::packTextures).thenReturn(true);
            when(quad.getNominalFace()).thenReturn(Direction.WEST, Direction.EAST, Direction.WEST);
            assertEquals(0x85, (int) mark.invoke(5, quad, material, sprite));
            assertEquals(0x8d, (int) mark.invoke(5, quad, material, sprite));
            when(slice.getBrightness(LightLayer.SKY, pos)).thenReturn(15);
            assertEquals(0x9d, (int) mark.invoke(5, quad, material, sprite)); // outdoors, facing a wall
        }
        String fragment = BloomShaderSource.fragment("layout(location = 1) in vec2 v_TexCoord;\nfragColor = calculateFinalColor(color);");
        assertTrue(fragment.contains("if (pt_kind != 64u) visible *= 0.5"));
        assertTrue(fragment.contains("pt_kind == 128u || pt_kind == 224u) ? 0u"));
    }

    @Test
    void spriteKindAndStrengthRemainIndependent() throws Throwable {
        var lookup = MethodHandles.privateLookupIn(BloomQuadMixin.class, MethodHandles.lookup());
        var bits = lookup.findStatic(BloomQuadMixin.class, "pt$spriteBits", MethodType.methodType(int.class, String.class));
        var cases = Map.of("lava_still", 0xc0, "torch", 0x40, "magma", 0x20, "furnace_front_on", 0x60,
                "sea_pickle", 0xa0, "amethyst_cluster", 0xa8, "lantern", 0x50, "white_candle_lit", 0xb8,
                "custom_candle_lit", 0, "stone", 0);
        for (var entry : cases.entrySet()) {
            assertEquals(entry.getValue().intValue(), (int) bits.invokeExact("block/" + entry.getKey()));
        }
    }
}
