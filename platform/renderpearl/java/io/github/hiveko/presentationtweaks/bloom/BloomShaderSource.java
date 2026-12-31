package io.github.hiveko.presentationtweaks.bloom;

/** Add code only behind a dedicated pipeline define. Sodium and Sky Fade's original shader remain unchanged
 * in every other variant, including Iris, OIT and when bloom is disabled. Never replace a shared vanilla shader.
 */
public final class BloomShaderSource {
    private static final String VERT = "layout(location = 1) out vec2 v_TexCoord;";
    private static final String FRAG = "layout(location = 1) in vec2 v_TexCoord;";
    private static final String OUTPUT = "fragColor = calculateFinalColor(color);";
    private BloomShaderSource() {}

    public static String vertex(String source) {
        if (source == null || !source.contains(VERT) || !source.contains("_vert_init();")) return source;
        // PT_BLOOM_DARK ("only in the dark"): how bright the spot is without any lamp. The light map is read a
        // second time with the vertex's sky light and no block light; the game redraws that map all the time, so
        // the value follows the time of day, the weather and the dimension. Only for marked faces.
        String ambient = """
                #ifdef PT_BLOOM
                pt_Emission = _material_params & 248u;
                #if defined(PT_BLOOM_DARK) && !defined(OIT_ALPHA_ONLY)
                %s#endif
                #endif
                """.formatted(BloomShaderText.terrainAmbient("pt_Emission != 0u"));
        return source.replace(VERT, VERT + "\n#ifdef PT_BLOOM\nlayout(location = 4) flat out uint pt_Emission;\n"
                        + "#ifdef PT_BLOOM_DARK\nlayout(location = 5) out float pt_Ambient;\n#endif\n#endif")
                .replace("_vert_init();", "_vert_init();\n" + ambient);
    }

    public static String fragment(String source) {
        if (source == null || !source.contains(FRAG) || !source.contains(OUTPUT)) return source;
        // Exact alpha mask, not a brightness threshold. RGB is left as it is.
        // Negative alpha is an experimental payload only in the CBBG float world target.
        // Keep it out of all translucent/OIT passes. The later resolve restores alpha to 1.
        String fade = source.contains("float v_fadeFactor;") ? "v_fadeFactor" : "fadeFactor";
        String payload = """
                #if defined(PT_BLOOM) && !defined(OIT_ACCUMULATE) && !defined(OIT_ALPHA_ONLY)
                if (pt_Emission != 0u) {
                    // bits 5 to 7 say what kind of light it is, bits 3 and 4 how strong (list textures only)
                    uint pt_kind = pt_Emission & 224u;
                    float visible = 1.0;
                #if defined(USE_FOG) || defined(PT_BLOOM_ALWAYS_FOG)
                    visible = min(%s, 1.0 - total_fog_value(v_FragDistance.y, v_FragDistance.x,
                           u_EnvironmentFog.x, u_EnvironmentFog.y, u_RenderFog.x, u_RenderFog.y));
                #endif
                %s}
                #endif
                """.formatted(fade, BloomShaderText.TERRAIN_MARK);
        if (source.contains("float v_fadeFactor;")) payload = payload.replace("defined(PT_BLOOM_ALWAYS_FOG)", "1");
        return source.replace(FRAG, FRAG + "\n#ifdef PT_BLOOM\nlayout(location = 4) flat in uint pt_Emission;\n"
                        + "#ifdef PT_BLOOM_DARK\nlayout(location = 5) in float pt_Ambient;\n#endif\n#endif")
                .replace(OUTPUT, OUTPUT + "\n" + payload);
    }

    // ---- The game's item shader (core/item), for light sources as items. See BloomItemGlow.

    private static final String ITEM_OUT = "layout(location = 5) out vec2 texCoord0;";
    private static final String ITEM_LIGHT = "lightMapColor = sample_lightmap(Sampler2, UV2);";

    /**
     * Only the vertex stage of the item shader gets code, and only for "only in the dark": how bright the item's
     * spot is without any lamp, the same second light map read as the terrain's. It is used by the mark draw alone
     * (the defines are set by its pipeline) and goes out at location 12, well away from the slots the game and
     * resource packs use for their own values (a pack with its own item shader was found at 7 and 8). The fragment
     * stage of the item shader is not touched: the mark is written by a shader of this mod in a draw of its own.
     */
    public static String itemVertex(String source) {
        boolean fits = source != null && source.contains(ITEM_OUT) && source.contains(ITEM_LIGHT);
        if (!fits) return source;
        return source.replace(ITEM_OUT, ITEM_OUT + """

                #if defined(PT_BLOOM_ITEM) && defined(PT_BLOOM_DARK)
                layout(location = 12) out float pt_ItemAmbient;
                #endif""")
                .replace(ITEM_LIGHT, ITEM_LIGHT + """

                #if defined(PT_BLOOM_ITEM) && defined(PT_BLOOM_DARK)
                    vec4 pt_sky = sample_lightmap(Sampler2, ivec2(0, UV2.y));
                    pt_ItemAmbient = max(pt_sky.r, max(pt_sky.g, pt_sky.b));
                #endif""");
    }

    // ---- The game's particle shader (core/particle). See BloomParticles.

    private static final String PARTICLE_OUT = "layout(location = 3) out vec4 vertexColor;";
    private static final String PARTICLE_LIGHT = "vertexColor = Color * sample_lightmap(Sampler2, UV2);";
    private static final String PARTICLE_IN = "layout(location = 3) in vec4 vertexColor;";
    private static final String PARTICLE_OUTPUT = "fragColor = calculateFinalColor(color);";

    public static String particleVertex(String source) {
        boolean fits = source != null && source.contains(PARTICLE_OUT) && source.contains(PARTICLE_LIGHT);
        if (!fits) return source;
        return source.replace(PARTICLE_OUT, PARTICLE_OUT + """

                #if defined(PT_BLOOM_PARTICLE) && defined(PT_BLOOM_DARK)
                layout(location = 4) out float pt_ParticleAmbient;
                #endif""")
                .replace(PARTICLE_LIGHT, PARTICLE_LIGHT + """

                #if defined(PT_BLOOM_PARTICLE) && defined(PT_BLOOM_DARK)
                    vec4 pt_sky = sample_lightmap(Sampler2, ivec2(0, UV2.y));
                    pt_ParticleAmbient = max(pt_sky.r, max(pt_sky.g, pt_sky.b));
                #endif""");
    }

    /**
     * Solid layer (no blending): a particle tagged with a vertex alpha of 254/255 gets the mark where the alpha
     * goes; every other particle is written as the game writes it. Glow layer (PT_BLOOM_PARTICLE_ADD, blend ONE, ONE
     * for colour and for alpha): the light is added to the picture, and the mark is added to the picture's alpha.
     * An opaque picture holds 1 there, so the mark is written as "mark minus 1"; a pixel too faint to glow adds 0
     * and leaves the alpha, and a mark that is already there, as it is.
     *
     * <p>PT_BLOOM_OIT (26.4, the last step of Improved Transparency): only the mark is added, as far as the
     * see-through things in front of the particle let it through. The game drew the colours before.</p>
     */
    public static String particleFragment(String source) {
        boolean fits = source != null && source.contains(PARTICLE_IN) && source.contains(PARTICLE_OUTPUT);
        if (!fits) return source;
        return source.replace(PARTICLE_IN, PARTICLE_IN + """

                #if defined(PT_BLOOM_PARTICLE) && defined(PT_BLOOM_DARK)
                layout(location = 4) in float pt_ParticleAmbient;
                #endif""")
                .replace(PARTICLE_OUTPUT, PARTICLE_OUTPUT + """

                #if defined(PT_BLOOM_PARTICLE) && (defined(PT_BLOOM_OIT) || !defined(OIT_ALPHA_ONLY) && !defined(OIT_ACCUMULATE))
                    {
                        float pt_clear = 1.0 - total_fog_value(sphericalVertexDistance, cylindricalVertexDistance,
                                FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd);
                """ + BloomShaderText.PARTICLE_MARK + """
                #ifdef PT_BLOOM_OIT
                        fragColor = vec4(0.0, 0.0, 0.0, fragColor.a
                                * sampleTransmittance(normalizeDepth(gl_FragCoord.z), 1.0 - color.a));
                #endif
                    }
                #endif""");
    }
}
