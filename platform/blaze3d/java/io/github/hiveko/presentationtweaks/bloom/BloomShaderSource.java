package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.shaders.ShaderType;
import net.minecraft.resources.Identifier;

/**
 * Adds the bloom's code to shaders the game compiles on Minecraft 1.21.11 to 26.2: its item and particle shaders and,
 * on 26.2, Sodium's terrain shader. Only behind defines that the bloom's own pipelines set, so every other variant is
 * unchanged. A source that does not look as expected (a resource pack's own shader) is handed back as it was.
 *
 * <p>These versions match what the vertex stage gives and what the fragment stage takes by name, without numbered
 * places, and they end their fragment shaders with the fog. The bloom's code is put behind that, at the end of main;
 * it does not matter whether Sky Fade has changed the fog line before or changes it after this.</p>
 */
public final class BloomShaderSource {
    private static final Identifier PARTICLE = Identifier.withDefaultNamespace("core/particle");

    private BloomShaderSource() {}

    /** Which stage of {@link BloomShaderGate} this source is, or -1 for any other shader. */
    public static int stage(Identifier id, ShaderType type) {
        if (type == ShaderType.VERTEX && ItemSheets.VERTEX.equals(id)) return BloomShaderGate.ITEM_VERTEX;
        if (!PARTICLE.equals(id)) return -1;
        return type == ShaderType.VERTEX ? BloomShaderGate.PARTICLE_VERTEX : BloomShaderGate.PARTICLE_FRAGMENT;
    }

    public static String patch(String source, Identifier id, ShaderType type) {
        if (source == null) return null;
        boolean vertex = type == ShaderType.VERTEX;
        if (id.getNamespace().equals("sodium")) {
            String name = id.getPath().substring(id.getPath().lastIndexOf('/') + 1);
            if (!name.startsWith("block_layer_opaque")) return source;
            return vertex ? BloomTerrainSource.vertex(source)
                    : BloomTerrainSource.fragment(source, BloomTerrainSource.TWO_FOGS);
        }
        return switch (stage(id, type)) {
            case BloomShaderGate.ITEM_VERTEX -> BloomShaderText.withPlaceLight(source, "out vec2 texCoord0;", "PT_BLOOM_ITEM", "pt_ItemAmbient");
            case BloomShaderGate.PARTICLE_VERTEX -> BloomShaderText.withPlaceLight(source, "out vec4 vertexColor;", "PT_BLOOM_PARTICLE", "pt_ParticleAmbient");
            case BloomShaderGate.PARTICLE_FRAGMENT -> particleFragment(source);
            default -> source;
        };
    }

    /** As on 26.3: the solid layer's tagged particles write the mark, the glow layer adds its light and the mark. */
    static String particleFragment(String source) {
        int declared = source.indexOf("in vec4 vertexColor;");
        int end = source.lastIndexOf('}');
        if (declared < 0 || end < declared || !source.contains("fragColor = apply_fog(color,")) return source;
        String mark = """

                #ifdef PT_BLOOM_PARTICLE
                    {
                        float pt_clear = 1.0 - total_fog_value(sphericalVertexDistance, cylindricalVertexDistance,
                                FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd);
                """ + BloomShaderText.PARTICLE_MARK + """
                    }
                #endif
                """;
        return BloomTerrainSource.afterLine(source.substring(0, end) + mark + source.substring(end), declared,
                "\n#if defined(PT_BLOOM_PARTICLE) && defined(PT_BLOOM_DARK)\nin float pt_ParticleAmbient;\n#endif");
    }
}
