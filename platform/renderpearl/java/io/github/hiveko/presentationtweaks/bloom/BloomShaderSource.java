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
        return source.replace(VERT, VERT + "\n#ifdef PT_BLOOM\nlayout(location = 4) flat out uint pt_Emission;\n#endif")
                .replace("_vert_init();", "_vert_init();\n#ifdef PT_BLOOM\npt_Emission = _material_params & 192u;\n#endif");
    }

    public static String fragment(String source) {
        if (source == null || !source.contains(FRAG) || !source.contains(OUTPUT)) return source;
        // Exact alpha mask, not a brightness threshold. RGB is left as it is, except for lava (see below).
        // Negative alpha is an experimental payload only in the CBBG float world target.
        // Keep it out of all translucent/OIT passes. The later resolve restores alpha to 1.
        String fade = source.contains("float v_fadeFactor;") ? "v_fadeFactor" : "fadeFactor";
        String payload = """
                #if defined(PT_BLOOM) && !defined(OIT_ACCUMULATE) && !defined(OIT_ALPHA_ONLY)
                if (pt_Emission != 0u) {
                    float visible = 1.0;
                #if defined(USE_FOG) || defined(PT_BLOOM_ALWAYS_FOG)
                    visible = min(%s, 1.0 - total_fog_value(v_FragDistance.y, v_FragDistance.x,
                           u_EnvironmentFog.x, u_EnvironmentFog.y, u_RenderFog.x, u_RenderFog.y));
                #endif
                    // Native torch/lantern sprites contain non-light parts too.
                    if ((pt_Emission & 128u) == 0u)
                        visible *= smoothstep(0.18, 0.60, max(color.r, max(color.g, color.b)));
                    visible *= clamp(color.a, 0.0, 1.0);
                    if (visible > 0.002) fragColor.a = -8.0 * visible;
                    // Lava (both bits set) glows by itself. Its colour is lifted here in the picture, so that FXAA
                    // smooths its edges like any other: dark parts gain most and nothing passes full brightness
                    // (c*5 / (1 + c*4)), then green and blue are taken back a little, which keeps it orange and not
                    // pale yellow. Fog takes the change back with distance.
                    if (pt_Emission == 192u) {
                        vec3 lava = clamp(fragColor.rgb, 0.0, 1.0);
                        lava = lava * 5.0 / (1.0 + lava * 4.0) * vec3(1.0, 0.90, 0.60);
                        fragColor.rgb = mix(fragColor.rgb, lava, visible);
                    }
                }
                #endif
                """.formatted(fade);
        if (source.contains("float v_fadeFactor;")) payload = payload.replace("defined(PT_BLOOM_ALWAYS_FOG)", "1");
        return source.replace(FRAG, FRAG + "\n#ifdef PT_BLOOM\nlayout(location = 4) flat in uint pt_Emission;\n#endif")
                .replace(OUTPUT, OUTPUT + "\n" + payload);
    }
}
