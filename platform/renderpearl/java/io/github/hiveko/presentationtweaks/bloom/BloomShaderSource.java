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
                pt_Ambient = 0.0;
                if (pt_Emission != 0u) {
                    vec3 pt_sky = texture(u_LightTex, vec2(0.03125, _vert_tex_light_coord.y)).rgb;
                    pt_Ambient = max(pt_sky.r, max(pt_sky.g, pt_sky.b));
                }
                #endif
                #endif
                """;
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
                    // What the three bits say (see BloomQuadMixin): 128 an emissive quad and 192 lava, which glow as
                    // they are; 64 a list texture and 32 one at half strength, where the brighter pixels glow; 96 a
                    // torch; 160 a list texture judged by its own colour; 224 a tiny emissive quad.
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
                    } else if (pt_kind == 64u || pt_kind == 32u) {
                        // Native lantern and other list sprites contain non-light parts too.
                        visible *= smoothstep(0.18, 0.60, max(color.r, max(color.g, color.b)));
                        if (pt_kind == 32u) visible *= 0.5;
                    }
                    // 224: an emissive quad only a few pixels large (fireflies, eyeblossom); four times the glow
                    else if (pt_kind == 224u) gain = 4.0;
                    // The strength of a list texture. 8: a quarter (amethyst). 16: one and a half times (glow lichen,
                    // lanterns). 24: three quarters (candles). The mark holds a weight of up to 8, so the
                    // stronger one stays inside it. Lava does not use the gain.
                    uint pt_step = pt_Emission & 24u;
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
                }
                #endif
                """.formatted(fade);
        if (source.contains("float v_fadeFactor;")) payload = payload.replace("defined(PT_BLOOM_ALWAYS_FOG)", "1");
        return source.replace(FRAG, FRAG + "\n#ifdef PT_BLOOM\nlayout(location = 4) flat in uint pt_Emission;\n"
                        + "#ifdef PT_BLOOM_DARK\nlayout(location = 5) in float pt_Ambient;\n#endif\n#endif")
                .replace(OUTPUT, OUTPUT + "\n" + payload);
    }

    // ---- The game's item shader (core/item), for light sources as items. See BloomItemGlow.

    private static final String ITEM_OUT = "layout(location = 5) out vec2 texCoord0;";
    private static final String ITEM_LIGHT = "lightMapColor = sample_lightmap(Sampler2, UV2);";
    private static final String ITEM_IN = "layout(location = 5) in vec2 texCoord0;";
    private static final String ITEM_OUTPUT = "fragColor = calculateFinalColor(color);";
    private static final String ITEM_SAMPLE = "vec4 color = texture(Sampler0, texCoord0);";

    /** How bright the item's spot is without any lamp, for "only in the dark": the same second read as the terrain's. */
    public static String itemVertex(String source) {
        boolean fits = source != null && source.contains(ITEM_OUT) && source.contains(ITEM_LIGHT);
        BloomItemGlow.patched(true, fits);
        if (!fits) return source;
        return source.replace(ITEM_OUT, ITEM_OUT + """

                #if defined(PT_BLOOM_ITEM) && defined(PT_BLOOM_DARK)
                layout(location = 7) out float pt_ItemAmbient;
                #endif""")
                .replace(ITEM_LIGHT, ITEM_LIGHT + """

                #if defined(PT_BLOOM_ITEM) && defined(PT_BLOOM_DARK)
                    vec4 pt_sky = sample_lightmap(Sampler2, ivec2(0, UV2.y));
                    pt_ItemAmbient = max(pt_sky.r, max(pt_sky.g, pt_sky.b));
                #endif""");
    }

    /**
     * The mark of an item's face, written where the game puts the alpha (the cut-out item pipeline does not blend).
     * The rule is the terrain's for own-colour textures: the brighter texels of the texture glow, and because the
     * glow is taken from the picture, which holds the lit colour, the weight undoes the light, at most eight times.
     * The two limits and the strength come from the pipeline variant's defines.
     */
    public static String itemFragment(String source) {
        boolean fits = source != null && source.contains(ITEM_IN) && source.contains(ITEM_OUTPUT) && source.contains(ITEM_SAMPLE);
        BloomItemGlow.patched(false, fits);
        if (!fits) return source;
        // the texel the game has just read is kept, so the rule needs no second texture read
        return source.replace(ITEM_SAMPLE, ITEM_SAMPLE + """

                #ifdef PT_BLOOM_ITEM
                    vec4 pt_texel = color;
                #endif""")
                .replace(ITEM_IN, ITEM_IN + """

                #if defined(PT_BLOOM_ITEM) && defined(PT_BLOOM_DARK)
                layout(location = 7) in float pt_ItemAmbient;
                #endif""")
                .replace(ITEM_OUTPUT, ITEM_OUTPUT + """

                #if defined(PT_BLOOM_ITEM) && !defined(OIT_ALPHA_ONLY) && !defined(OIT_ACCUMULATE)
                    {
                        float pt_weight = PT_BLOOM_ITEM_GAIN * smoothstep(PT_BLOOM_ITEM_LOW, PT_BLOOM_ITEM_HIGH,
                                max(pt_texel.r, max(pt_texel.g, pt_texel.b)));
                        vec3 pt_lit = lightMapColor.rgb * vertexColor.rgb;
                        pt_weight *= clamp(1.0 / max(max(pt_lit.r, max(pt_lit.g, pt_lit.b)), 0.125), 1.0, 8.0);
                        pt_weight *= 1.0 - total_fog_value(sphericalVertexDistance, cylindricalVertexDistance,
                                FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd);
                    #ifdef PT_BLOOM_DARK
                        pt_weight *= 1.0 - smoothstep(0.60, 0.92, pt_ItemAmbient);
                    #endif
                        if (pt_weight > 0.002) fragColor.a = -8.0 * min(pt_weight, 8.0);
                    }
                #endif""");
    }

    // ---- The game's particle shader (core/particle). See BloomParticles.

    private static final String PARTICLE_OUT = "layout(location = 3) out vec4 vertexColor;";
    private static final String PARTICLE_LIGHT = "vertexColor = Color * sample_lightmap(Sampler2, UV2);";
    private static final String PARTICLE_IN = "layout(location = 3) in vec4 vertexColor;";
    private static final String PARTICLE_OUTPUT = "fragColor = calculateFinalColor(color);";

    public static String particleVertex(String source) {
        boolean fits = source != null && source.contains(PARTICLE_OUT) && source.contains(PARTICLE_LIGHT);
        BloomParticles.patched(true, fits);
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
     */
    public static String particleFragment(String source) {
        boolean fits = source != null && source.contains(PARTICLE_IN) && source.contains(PARTICLE_OUTPUT);
        BloomParticles.patched(false, fits);
        if (!fits) return source;
        return source.replace(PARTICLE_IN, PARTICLE_IN + """

                #if defined(PT_BLOOM_PARTICLE) && defined(PT_BLOOM_DARK)
                layout(location = 4) in float pt_ParticleAmbient;
                #endif""")
                .replace(PARTICLE_OUTPUT, PARTICLE_OUTPUT + """

                #if defined(PT_BLOOM_PARTICLE) && !defined(OIT_ALPHA_ONLY) && !defined(OIT_ACCUMULATE)
                    {
                        float pt_clear = 1.0 - total_fog_value(sphericalVertexDistance, cylindricalVertexDistance,
                                FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd);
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
                    }
                #endif""");
    }
}
