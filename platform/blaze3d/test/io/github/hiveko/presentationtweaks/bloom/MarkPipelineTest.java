package io.github.hiveko.presentationtweaks.bloom;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.mojang.blaze3d.shaders.ShaderType;
import com.mojang.blaze3d.systems.RenderSystem;
import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import io.github.hiveko.presentationtweaks.mixin.bloom.RenderTypeAccessor;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class MarkPipelineTest {

    @BeforeAll
    static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void patchesOnlyTheRequestedShaderStage() {
        var particle = Identifier.withDefaultNamespace("core/particle");
        String vertex = "out vec4 vertexColor;\nvoid main(){\ncolor = sample_lightmap(Sampler2, UV2);\n}";
        String item = vertex.replace("vec4 vertexColor", "vec2 texCoord0");
        assertTrue(BloomShaderSource.patch(item, ItemSheets.VERTEX, ShaderType.VERTEX).contains("pt_ItemAmbient"));
        assertTrue(BloomShaderSource.patch(vertex, particle, ShaderType.VERTEX).contains("pt_ParticleAmbient"));
        String fragment = "in vec4 vertexColor;\nvoid main(){fragColor = apply_fog(color, fog);}";
        assertTrue(BloomShaderSource.patch(fragment, particle, ShaderType.FRAGMENT).contains("pt_clear"));
        String helper = "\nvoid helper() { }";
        String nested = fragment.replace("void main(){", "/* void main() {} */ void prior(){} void main(void){\n"
                + "if (true) { /* } */ } // }\n");
        String patched = BloomShaderSource.particleFragment(nested + helper);
        assertTrue(patched.endsWith("}" + helper));
        assertTrue(patched.indexOf("pt_clear") > patched.indexOf("fragColor = apply_fog"));
        for (String invalid : List.of("}", "in vec4 vertexColor;", vertex, fragment.replace("main", "helper"),
                fragment.replace("fragColor", "/* fragColor").replace("}", "*/}"),
                fragment.replace("}", "/* }"), fragment.replace("}", "// }"), fragment.replace("}", "")))
            assertSame(invalid, BloomShaderSource.patch(invalid, particle, ShaderType.FRAGMENT));
        assertNull(BloomShaderSource.patch(null, particle, ShaderType.VERTEX));
        for (String name : List.of("other", "sodium:chunk/other", "sodium:chunk/block_layer_opaque")) {
            for (var stage : List.of(ShaderType.VERTEX, ShaderType.FRAGMENT)) {
                assertEquals("unrelated", BloomShaderSource.patch("unrelated", Identifier.parse(name), stage));
            }
        }
    }

    @Test
    void terrainBloomStaysInsideMainWhenAPackAppendsAHelper() {
        var terrain = Identifier.parse("sodium:blocks/block_layer_opaque");
        String header = "in vec2 v_TexCoord;\nuniform sampler2D u_BlockTex;\nout vec4 fragColor;\n";
        String tail = "\nvoid helper() { /* } */ }\n";
        for (String equals : List.of(" = ", "=")) {
            String body = "void main(void) {\n    vec4 color = texture(u_BlockTex, v_TexCoord);\n"
                    + "    if (color.a < 0.1) { discard; } // }\n    fragColor" + equals + "color;\n";
            String patched = BloomShaderSource.patch(header + body + "}" + tail, terrain, ShaderType.FRAGMENT);
            int mark = patched.indexOf("if (pt_Emission != 0u)");
            int start = patched.indexOf(body);
            assertTrue(start >= 0);
            assertTrue(mark >= start + body.length());
            assertTrue(patched.endsWith("#endif\n}" + tail));
        }
        for (String invalid : List.of("void main() { /* fragColor = color; */ }",
                "void main() { if (fragColor == color) discard; }",
                "void main() {} void other() { fragColor = color; }",
                "void helper() { fragColor = color; }", "void main() { fragColor = color;")) {
            String source = header + invalid + tail;
            assertSame(source, BloomShaderSource.patch(source, terrain, ShaderType.FRAGMENT));
        }
    }

    @Test
    void shaderRulesRespectTheTextureCutoutAndGain() {
        assertEquals("", MarkShaders.cutout(null));
        assertEquals("0.1", MarkShaders.cutout("0.10000"));
        assertNull(MarkShaders.cutout("0.3"));
        assertNull(MarkShaders.cutout("invalid"));
        for (int i = 0; i <= MarkShaders.FRAME_DARK; i++) {
            var defines = MarkShaders.item(i);
            boolean frame = i >= MarkShaders.FRAME;
            assertEquals(frame, defines.flags().contains("PT_BLOOM_FRAME"));
            assertEquals(frame ? i == MarkShaders.FRAME_DARK : i >= 6, defines.flags().contains("PT_BLOOM_DARK"));
            if (frame) assertEquals("0.5", defines.values().get("PT_BLOOM_ITEM_GAIN"));
        }
        var cull = new MarkShaders.Rules(true, true, "0.1", null);
        assertTrue(cull.suffix().endsWith("_dark_cull_cutout_0_1"));
        assertEquals("0.1", MarkShaders.creature(cull).values().get("PT_SOURCE_CUTOUT"));
        assertFalse(MarkShaders.creature(new MarkShaders.Rules(false, false, "", null)).flags().contains("PT_BLOOM_DARK"));
        assertTrue(MarkShaders.particle(true, true).flags().contains("PT_BLOOM_PARTICLE_ADD"));
    }

    @Test
    void keepsAlphaOnlyMarkPipelinesSeparateAndReusesCompatibleTypes() {
        var texture = Identifier.parse("test:eyes");
        var format = mock(WorldFormat.class);
        when(format.suffix()).thenReturn("_test");
        assertNull(BloomItemPipeline.type(-1, 0));
        assertNull(MarkTypes.frame(false));
        assertNull(BloomCreaturePipeline.type(texture, false, null));
        try (var pass = mockStatic(BloomPass.class); var accessor = mockStatic(RenderTypeAccessor.class);
             var render = mockStatic(RenderSystem.class)) {
            pass.when(BloomPass::format).thenReturn(format);
            accessor.when(() -> RenderTypeAccessor.pt$create(anyString(), any())).thenAnswer(call ->
                    mock(RenderType.class, withSettings().extraInterfaces(BloomMarkType.class)));
            assertEquals(0, BloomItemPipeline.atlas(Sheets.translucentBlockItemSheet()));
            assertEquals(1, BloomItemPipeline.atlas(Sheets.translucentItemSheet()));
            assertEquals(-1, BloomItemPipeline.atlas(mock(RenderType.class)));
            assertNull(BloomItemPipeline.type(-1, 0));
            assertNull(BloomItemPipeline.type(2, 0));
            assertNull(BloomItemPipeline.type(0, -1));
            assertNull(BloomItemPipeline.type(0, 100));
            var item = BloomItemPipeline.type(0, 0);
            assertNotNull(item);
            assertSame(item, BloomItemPipeline.type(0, 0));
            assertNotSame(item, BloomItemPipeline.type(1, 0));
            var frame = MarkTypes.frame(false);
            assertNotNull(frame);
            assertSame(frame, MarkTypes.frame(false));
            assertNotSame(frame, MarkTypes.frame(true));
            var eyes = RenderTypes.entityCutout(texture);
            var type = BloomCreaturePipeline.type(texture, true, eyes);
            assertNotNull(type);
            assertSame(type, BloomCreaturePipeline.type(texture, true, eyes));
            assertNotSame(type, BloomCreaturePipeline.type(texture, false, null));
            assertNull(BloomCreaturePipeline.type(texture, false, mock(RenderType.class)));
            BloomCreaturePipeline.reset();
            assertNotSame(type, BloomCreaturePipeline.type(texture, true, eyes));
            var errors = new ArrayList<RuntimeException>();
            assertFalse(MarkSetup.ready(eyes.pipeline(), "test", errors::add));
            assertEquals(1, errors.size());
            assertTrue(MarkDraws.allowed(eyes.pipeline()));
        }
    }

    @Test
    void checksCompiledVariantsAndFallsBackOnFailure() {
        var sky = RenderPipelines.CELESTIAL;
        var opaque = RenderPipelines.OPAQUE_PARTICLE;
        var translucent = RenderPipelines.TRANSLUCENT_PARTICLE;
        var format = mock(WorldFormat.class);
        when(format.suffix()).thenReturn("_test");
        assertSame(sky, BloomSkyPipeline.select(sky, CelestialMark.NONE));
        assertSame(opaque, ((BloomParticlePipeline) BloomParticlePipeline.key(opaque)).base());
        assertTrue(MarkShaders.acceptsParticle(opaque, false));
        assertTrue(MarkShaders.acceptsParticle(translucent, true));
        assertFalse(MarkShaders.acceptsParticle(translucent, false));
        assertFalse(MarkShaders.acceptsParticle(opaque, true));
        assertFalse(MarkShaders.acceptsParticle(sky, true));
        try (var pass = mockStatic(BloomPass.class); var settings = mockStatic(BloomSettings.class);
             var particles = mockStatic(BloomParticles.class); var dark = mockStatic(BloomDark.class);
             var render = mockStatic(RenderSystem.class); var setup = mockStatic(MarkSetup.class)) {
            pass.when(BloomPass::format).thenReturn(format);
            pass.when(BloomPass::marking).thenReturn(true);
            settings.when(BloomSettings::sunAndMoon).thenReturn(true);
            particles.when(BloomParticles::on).thenReturn(true);
            render.when(RenderSystem::isOnRenderThread).thenReturn(true);
            assertSame(sky, BloomSkyPipeline.select(sky, CelestialMark.SUN));
            assertSame(opaque, BloomParticlePipeline.select(opaque, false));
            setup.when(() -> MarkSetup.compiles(any())).thenReturn(true);
            var sun = BloomSkyPipeline.select(sky, CelestialMark.SUN);
            assertNotSame(sky, sun);
            assertSame(sun, BloomSkyPipeline.select(sky, CelestialMark.SUN));
            assertNotSame(sun, BloomSkyPipeline.select(sky, CelestialMark.MOON));
            assertSame(opaque, BloomSkyPipeline.select(opaque, CelestialMark.SUN));
            assertNotSame(opaque, BloomParticlePipeline.select(opaque, false));
            dark.when(BloomDark::test).thenReturn(true);
            assertNotSame(translucent, BloomParticlePipeline.select(translucent, true));
            BloomParticlePipeline.reloaded();
            pass.when(BloomPass::skyFailure).thenReturn(true);
            assertSame(sky, BloomSkyPipeline.select(sky, CelestialMark.MOON));
        }
    }
}
