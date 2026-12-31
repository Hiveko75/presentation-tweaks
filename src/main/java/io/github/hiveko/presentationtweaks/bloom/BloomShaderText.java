package io.github.hiveko.presentationtweaks.bloom;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The bloom's shader code that is the same on every Minecraft version: how a marked face of the terrain and a glowing
 * particle turn into a mark. What a version calls its own values (fog, light map) is handed in; where the code goes in
 * is up to {@code BloomShaderSource} and, for the Sodium versions with their own OpenGL code, {@code BloomTerrainSource}.
 */
public final class BloomShaderText {
    private static final String LIGHT = "sample_lightmap(Sampler2, UV2)";
    private static final String FETCH = "texelFetch(Sampler2, UV2 / 16, 0)";

    private static final Pattern MAIN_TOKEN = Pattern.compile(
            "//|/\\*|\\bvoid\\s+main\\s*\\(\\s*(?:void\\s*)?\\)\\s*\\{|[{}]|\\bfragColor\\s*=(?!=)");

    private BloomShaderText() {}

    /** Only patch a fragment shader with the expected output inside main. Packs may append helper functions. */
    public static int mainEnd(String source, String output) {
        Matcher tokens = MAIN_TOKEN.matcher(source);
        while (nextToken(tokens, source)) {
            if (tokens.group().startsWith("void")) return bodyEnd(tokens, source, output);
        }
        return -1;
    }

    private static int bodyEnd(Matcher tokens, String source, String output) {
        int depth = 1;
        boolean writesColor = false;
        while (nextToken(tokens, source)) {
            switch (tokens.group()) {
                case "{" -> depth++;
                case "}" -> {
                    depth--;
                    if (depth == 0) return writesColor ? tokens.start() : -1;
                }
                default -> writesColor |= source.startsWith(output, tokens.start());
            }
        }
        return -1;
    }

    private static boolean nextToken(Matcher tokens, String source) {
        while (tokens.find()) {
            if (source.charAt(tokens.start()) != '/') return true;
            String end = tokens.group().equals("//") ? "\n" : "*/";
            int close = source.indexOf(end, tokens.end());
            if (close < 0) return false;
            tokens.region(close + end.length(), source.length());
        }
        return false;
    }

    /**
     * Terrain, vertex stage: how bright the spot is without any lamp, for a face that {@code marked} is true for.
     * The light map is read a second time with the vertex's sky light and no block light.
     */
    public static String terrainAmbient(String marked) {
        return """
            pt_Ambient = 0.0;
            if (%s) {
                // An emissive quad is drawn at full light, so its own sky light says nothing about the place.
                // Its mark brings the place's real sky light along in bits 3 and 4, in four steps (0, 5, 10, 15;
                // see BloomQuadMixin).
                float pt_skyAt = _vert_tex_light_coord.y;
                uint pt_vkind = pt_Emission & 224u;
                if (pt_vkind == 128u || pt_vkind == 224u)
                    pt_skyAt = (5.0 * float((pt_Emission >> 3) & 3u) + 0.5) / 16.0;
                vec3 pt_sky = texture(u_LightTex, vec2(0.03125, pt_skyAt)).rgb;
                pt_Ambient = max(pt_sky.r, max(pt_sky.g, pt_sky.b));
            }
            """.formatted(marked);
    }

    /**
     * Terrain, fragment stage, for a marked face: the mark in place of the alpha. {@code visible} holds what the fog
     * leaves of the face. With PT_BLOOM_DARK the mark fades by {@code pt_Ambient}.
     */
    public static final String TERRAIN_MARK = """
                // What the three bits say (see BloomQuadMixin): 128 an emissive quad and 192 lava, which glow as
                // they are; 64 a list texture and 32 one at half strength, where the brighter pixels glow; 96 a
                // torch; 160 a list texture judged by its own colour; 224 half-strength magma with local sky.
                float gain = 1.0;
                if (pt_kind == 96u) {
                    // A torch: every face of the block is tagged, whatever a resource pack calls its textures,
                    // so the rule is stricter and looks at the texture's own colour, with the light and shade
                    // of the face taken out again. A flame is near full brightness there; wood is not.
                    vec3 texel = color.rgb / max(v_Color.rgb, vec3(0.004));
                    visible *= smoothstep(0.78, 0.95, max(texel.r, max(texel.g, texel.b)));
                } else if (pt_kind == 160u) {
                    // Candles, sea pickles: the ordinary rule, but on the texture's own colour, so the light on
                    // the face does not decide whether it counts. The glow is taken from the picture, which
                    // holds the lit colour; the gain undoes the light there too (v_Color is the vertex colour
                    // times the light), at most eight times. In full light it is 1.
                    vec3 texel = color.rgb / max(v_Color.rgb, vec3(0.004));
                    visible *= smoothstep(0.18, 0.60, max(texel.r, max(texel.g, texel.b)));
                    gain = clamp(1.0 / max(max(v_Color.r, max(v_Color.g, v_Color.b)), 0.125), 1.0, 8.0);
                } else if (pt_kind == 64u || pt_kind == 32u || pt_kind == 224u) {
                    // Native lantern and other list sprites contain non-light parts too.
                    visible *= smoothstep(0.18, 0.60, max(color.r, max(color.g, color.b)));
                    if (pt_kind != 64u) visible *= 0.5;
                }
                // The strength of a list texture. 8: a quarter (amethyst, candles). 16: one and a half
                // times (lanterns). 24: three quarters (not used now). The mark holds a weight of up to 8, so the
                // stronger one stays inside it. Lava does not use the gain.
                // Emissive quads and magma use these bits for sky light.
                uint pt_step = (pt_kind == 128u || pt_kind == 224u) ? 0u : (pt_Emission & 24u);
                if (pt_step == 8u) gain *= 0.25;
                else if (pt_step == 16u) gain = min(gain * 1.5, 8.0);
                else if (pt_step == 24u) gain *= 0.75;
                visible *= clamp(color.a, 0.0, 1.0);
            #ifdef PT_BLOOM_DARK
                // Only in the dark: full glow where the surroundings are dark (a cave, the night, a dim room),
                // none in open daylight. The limits are for the light map's values, which the brightness
                // setting raises: with it at three quarters, 0.6 is the open night and 0.92 just short of open daylight.
                visible *= 1.0 - smoothstep(0.60, 0.92, pt_Ambient);
            #endif
                // Lava is told apart further down the line by the side its marker is on: other lights use the
                // negative side (-8 times the weight; the weight is at most 1, or up to 8 with a gain), lava
                // 16 to 256 (see bloom_source.glsl). Its colour is not changed.
                if (visible > 0.002) fragColor.a = pt_kind == 192u ? 16.0 + 240.0 * visible : -8.0 * visible * gain;
            """;

    /** Particles, fragment stage, at the end of main: {@code pt_clear} holds what the fog leaves of the particle. */
    public static final String PARTICLE_MARK = """
                    float pt_dark = 1.0;
                #ifdef PT_BLOOM_DARK
                    pt_dark = 1.0 - smoothstep(0.60, 0.92, pt_ParticleAmbient);
                #endif
                #ifdef PT_BLOOM_PARTICLE_ADD
                    vec3 pt_added = color.rgb * color.a * pt_clear;
                    float pt_weight = pt_dark * smoothstep(0.18, 0.60, max(pt_added.r, max(pt_added.g, pt_added.b)));
                    fragColor = vec4(pt_added, pt_weight > 0.002 ? -8.0 * pt_weight - 1.0 : 0.0);
                #else
                    if (abs(vertexColor.a * 255.0 - 254.0) < 0.5) {
                        float pt_weight = pt_clear * pt_dark * smoothstep(0.18, 0.60, max(color.r, max(color.g, color.b)));
                        if (pt_weight > 0.002) fragColor.a = -8.0 * pt_weight;
                    }
                #endif
            """;

    /**
     * A vertex stage of the game that also hands on how bright the spot is without any lamp ("only in the dark"):
     * the light map a second time, with the sky light and no block light.
     */
    static String withPlaceLight(String source, String out, String define, String name) {
        boolean sampled = source.contains(LIGHT);
        int light = source.indexOf(sampled ? LIGHT : FETCH);
        int declared = source.indexOf(out);
        if (light < 0 || declared < 0) return source;
        String condition = "\n#if defined(" + define + ") && defined(PT_BLOOM_DARK)\n";
        String read = condition + "    vec4 pt_sky = " + (sampled ? "sample_lightmap(Sampler2, ivec2(0, UV2.y))"
                : "texelFetch(Sampler2, ivec2(0, UV2.y / 16), 0)") + ";\n    " + name
                + " = max(pt_sky.r, max(pt_sky.g, pt_sky.b));\n#endif";
        return BloomTerrainSource.afterLine(BloomTerrainSource.afterLine(source, light, read),
                declared, condition + "out float " + name + ";\n#endif");
    }
}
