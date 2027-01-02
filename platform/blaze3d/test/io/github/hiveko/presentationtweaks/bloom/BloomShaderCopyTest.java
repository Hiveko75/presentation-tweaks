package io.github.hiveko.presentationtweaks.bloom;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.minecraft.client.renderer.ShaderDefines;
import org.junit.jupiter.api.Test;

/**
 * Minecraft 1.21.1 to 26.2 have the glow's shaders in their own older form. What they work out must stay what the
 * files of 26.3 and 26.4 work out; only the way a shader names its inputs, outputs and imports differs.
 */
class BloomShaderCopyTest {
    private static final Path OLDER = Path.of("platform/blaze3d/resources/assets/presentation-tweaks/shaders");
    private static final Path NEWER = Path.of("platform/renderpearl/resources/assets/presentation-tweaks/shaders");
    private static final String LAST_STEP = "PT_BLOOM_OIT";
    private static final Pattern BLOCK_COMMENT = Pattern.compile("/\\*.*?\\*/", Pattern.DOTALL);
    private static final Pattern LICENCE_OR_COMMENT = Pattern.compile("/\\*.*?\\*/|//[^\n]*", Pattern.DOTALL);

    @Test
    void picturePassesWorkOutTheSame() throws IOException {
        for (String name : List.of("bloom_blur", "bloom_cleanup", "bloom_combine", "bloom_extract", "bloom_fxaa")) {
            assertEquals(core(NEWER.resolve("post/" + name + ".fsh")), core(OLDER.resolve("post/" + name + ".fsh")), name);
        }
        assertEquals(core(NEWER.resolve("include/fxaa_resolve.glsl")), core(OLDER.resolve("include/fxaa_resolve.glsl")));
        assertEquals(core(NEWER.resolve("post/fxaa.fsh")), core(OLDER.resolve("post/fxaa.fsh")));
        // the older versions keep the world's depth themselves, for the pixels no hand covers
        String source = Files.readString(OLDER.resolve("include/bloom_source.glsl"));
        assertTrue(source.contains("texelFetch(WorldDepthSampler"));
        assertEquals(core(NEWER.resolve("include/bloom_source.glsl")), core(source.lines()
                .filter(line -> !line.contains("WorldDepthSampler")).reduce("", (all, line) -> all + line + "\n")));
    }

    @Test
    void markShadersWorkOutTheSame() throws IOException {
        for (String name : List.of("bloom_creature_mark", "bloom_item_mark", "bloom_sky_light")) {
            Path older = OLDER.resolve("core/" + name + ".fsh");
            assertFalse(Files.readString(older).contains(LAST_STEP), name);
            assertEquals(main(NEWER.resolve("core/" + name + ".fsh")), main(older), name);
        }
    }

    /** Without the parts for the last step of Improved Transparency, which only 26.4 uses. */
    private static String withoutLastStep(String text) {
        var kept = new StringBuilder();
        int open = 0;
        for (String line : text.lines().toList()) {
            if (open > 0 ? line.startsWith("#if") : line.equals("#ifdef " + LAST_STEP)) open++;
            if (open == 0) kept.append(line).append('\n');
            else if (line.startsWith("#endif")) open--;
        }
        assertEquals(0, open);
        return kept.toString();
    }

    /**
     * Two limits of the older versions. The Vulkan compiler of 26.2 rejects a line that goes on behind a backslash.
     * And the game reads all text in front of an import with a pattern that needs stack for each letter of a block
     * comment, so a long one there ends the loading of every shader with a StackOverflowError.
     */
    @Test
    void staysInsideWhatTheGameCanRead() throws IOException {
        try (Stream<Path> files = Files.walk(OLDER)) {
            for (Path file : files.filter(Files::isRegularFile).filter(f -> f.toString().contains("bloom")
                    || f.endsWith("fxaa_resolve.glsl")).toList()) {
                String text = Files.readString(file).replace("\r\n", "\n");
                assertFalse(text.contains("\\\n"), file + " has a line that goes on behind a backslash");
                int last = text.lastIndexOf("#moj_import");
                var comments = BLOCK_COMMENT.matcher(last < 0 ? "" : text.substring(0, last));
                while (comments.find()) assertTrue(comments.group().length() < 500, file + " has a long comment before an import");
            }
        }
    }

    @Test
    void markCopiesReadOnlyTheirOwnPictures() {
        var all = List.of("Sampler0", "Sampler1", "Sampler2");
        var dark = ShaderDefines.builder().define("PT_BLOOM_DARK").build();
        assertEquals(List.of("Sampler0"), change(null, true).samplers(all));
        assertEquals(List.of("Sampler0", "Sampler2"), change(dark, true).samplers(all));
        assertSame(all, change(dark, false).samplers(all));
    }

    private static PipelineChange change(ShaderDefines defines, boolean markOnly) {
        return new PipelineChange("", null, defines, null, java.util.Optional.empty(), markOnly, false);
    }

    private static String core(Path file) throws IOException { return core(Files.readString(file)); }

    /** From the first line that computes something: no version, imports, inputs, outputs, comments or line breaks. */
    private static String core(String text) {
        StringBuilder selected = new StringBuilder();
        boolean precision = false;
        boolean include = true;
        for (String line : text.replace("\\\r\n", " ").replace("\\\n", " ").lines().toList()) {
            if (line.equals("#ifdef PT_KEEP_PRECISION") || line.equals("#ifndef PT_KEEP_PRECISION")) {
                precision = true;
                include = line.startsWith("#ifndef");
            } else if (precision && line.equals("#else")) {
                include = !include;
            } else if (precision && line.equals("#endif")) {
                precision = false;
                include = true;
            } else if (include) {
                selected.append(line).append('\n');
            }
        }
        assertFalse(precision, "Unterminated precision conditional");
        String own = selected.toString();
        return LICENCE_OR_COMMENT.matcher(own).replaceAll("")
                .replaceAll("(?m)^#(version|include|moj_import|extension).*$", "")
                .replaceAll("(?m)^(layout\\(location = \\d+\\) )?(in|out) .*;\\s*$", "")
                .replaceAll("(?m)^\\s*vec2 WorldDepthSize;\\s*$", "")
                .replaceAll("\\s+", "");
    }

    private static String main(Path file) throws IOException {
        String text = withoutLastStep(Files.readString(file));
        return core(text.substring(text.indexOf("void main()")));
    }
}
