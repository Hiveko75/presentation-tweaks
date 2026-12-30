package io.github.hiveko.presentationtweaks.bloom;

import static org.junit.jupiter.api.Assertions.*;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceProvider;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

/** Minecraft 1.21.1 reads the shader files of the versions after it, brought into its own form. */
class BloomShadersTest {
    private static final Path ASSETS = Path.of("platform/blaze3d/resources/assets/presentation-tweaks");
    private static final ResourceProvider FILES = id -> {
        Path file = ASSETS.resolve(id.getPath());
        return Files.isRegularFile(file)
                ? Optional.of(new Resource(Mockito.mock(PackResources.class), () -> Files.newInputStream(file))) : Optional.empty();
    };

    @Test
    void bringsEveryShaderIntoThisVersionsForm() throws IOException {
        for (String file : List.of("post/bloom_extract", "post/bloom_blur", "post/bloom_combine", "post/bloom_fxaa",
                "core/bloom_item_mark", "core/bloom_creature_mark", "core/bloom_sky_light")) {
            String source = Files.readString(ASSETS.resolve("shaders/" + file + ".fsh"));
            String made = BloomShaders.convert(FILES, source, "PT_KEEP_PRECISION", "PT_BLOOM_DARK");
            assertTrue(made.contains("#version 150\n#define PT_KEEP_PRECISION\n#define PT_BLOOM_DARK\n"), file);
            assertEquals(made.indexOf("#version"), made.lastIndexOf("#version"), file);
            for (String newer : List.of("#moj_import", "std140", "total_fog_value(", "sphericalVertexDistance", "\r")) {
                assertFalse(made.contains(newer), file + " still has " + newer);
            }
        }
        String extract = BloomShaders.convert(FILES, Files.readString(ASSETS.resolve("shaders/post/bloom_extract.fsh")));
        for (String value : List.of("BloomParams", "InvProjection0", "InvProjection3", "BloomMore")) {
            assertTrue(extract.contains("uniform vec4 " + value + ";"), value);
        }
        assertThrows(IOException.class, () -> BloomShaders.convert(FILES, "#moj_import <presentation-tweaks:missing.glsl>\n"));
    }

    @Test
    void rejectsImportCyclesButExpandsSharedIncludesEachTime() throws IOException {
        String a = "#moj_import <presentation-tweaks:a.glsl>";
        String b = "#moj_import <presentation-tweaks:b.glsl>";
        assertThrows(IOException.class, () -> BloomShaders.convert(includes(a, b), a));
        assertThrows(IOException.class, () -> BloomShaders.convert(includes(b, a), a));
        assertEquals("$1\n$1\n", BloomShaders.convert(includes(b, "$1\r\n"), a + a));
    }

    private static ResourceProvider includes(String first, String second) {
        return id -> {
            String body = id.getPath().endsWith("/a.glsl") ? first : second;
            return Optional.of(new Resource(Mockito.mock(PackResources.class),
                    () -> new ByteArrayInputStream(body.getBytes(StandardCharsets.UTF_8))));
        };
    }

    @Test
    void marksParticlesOnlyInAShaderItKnows() {
        String known = """
                #version 150
                #moj_import <fog.glsl>
                in float vertexDistance;
                in vec4 vertexColor;
                out vec4 fragColor;
                void main() {
                    fragColor = linear_fog(color, vertexDistance, FogStart, FogEnd, FogColor);
                }
                """;
        String tail = "\nvoid helper() { }\n";
        String marked = BloomShaders.particleFragment(known + tail);
        assertTrue(marked.endsWith("}\n" + tail));
        assertTrue(marked.indexOf("float pt_clear") < marked.indexOf("void helper"));
        assertTrue(marked.contains("in float pt_ParticleAmbient;"));
        assertTrue(marked.indexOf("float pt_clear") > marked.indexOf("fragColor = linear_fog"));
        for (String place : new String[] {"in vec4 vertexColor;", "vertexDistance;", "fragColor = linear_fog(color,"}) {
            String other = known.replace(place, "");
            assertSame(other, BloomShaders.particleFragment(other));
        }
    }
}
