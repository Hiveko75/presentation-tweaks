package io.github.hiveko.presentationtweaks.bloom;

/**
 * Adds the bloom's code to Sodium's terrain shader on Minecraft 1.21.1 to 26.2. The code goes in at the declaration of
 * the texture coordinate, at the start of the vertex stage's main and at the end of the fragment stage's, so it fits
 * Sodium's own text and the one Sky Fade has changed. A source without those places is handed back as it was.
 */
public final class BloomTerrainSource {
    /** Sodium 0.9.4 for Minecraft 26.1.2 and 26.2 calls the fade-in value by this name, and always has its fog. */
    private static final String NEW_FADE = "float v_fadeFactor;";

    /** What the fog leaves of a pixel, Minecraft 1.21.11 to 26.2: two fogs and the fade-in of new chunks. */
    public static final String TWO_FOGS = """
            min(fadeFactor, 1.0 - total_fog_value(v_FragDistance.y, v_FragDistance.x,
                    u_EnvironmentFog.x, u_EnvironmentFog.y, u_RenderFog.x, u_RenderFog.y))""";
    /** The same on Minecraft 1.21.1, with its one fog; the weights of Sodium's {@code _linearFog}. */
    public static final String ONE_FOG = """
            1.0 - (v_FragDistance <= u_FogStart ? 0.0 : v_FragDistance < u_FogEnd
                    ? smoothstep(u_FogStart, u_FogEnd, v_FragDistance) : 1.0) * u_FogColor.a""";

    /** The uniform of the shader's one program, see {@link #switchedVertex}. */
    public static final String SWITCH = "pt_Bloom";

    private static final String CALL = "_vert_init();";
    private static final String OUT = "out vec2 v_TexCoord;";
    private static final String IN = "in vec2 v_TexCoord;";

    private BloomTerrainSource() {}

    public static boolean isVertex(String source) {
        return source != null && source.contains(CALL) && source.contains(OUT) && source.contains("u_LightTex");
    }

    public static boolean isFragment(String source) {
        return source != null && source.contains(IN) && source.contains("u_BlockTex") && source.contains("fragColor")
                && !source.contains(CALL);
    }

    /**
     * For the Sodium that has one pipeline for each variant of its shader (26.2): the code sits behind the defines
     * PT_BLOOM and PT_BLOOM_DARK.
     */
    public static String vertex(String source) {
        return vertex(source, "#ifdef PT_BLOOM", "", "true", "defined(PT_BLOOM_DARK)", "pt_Emission != 0u");
    }

    public static String fragment(String source, String visible) {
        return fragment(source, "#ifdef PT_BLOOM", "", visible);
    }

    /**
     * For the Sodium versions with their own OpenGL code, which have one program for everything: the code is always
     * there, and the uniform {@link #SWITCH} says what a draw does with it. 0: no marks. 1: marks. 2: marks that fade
     * by how bright the place is ("only in the dark").
     */
    public static String switchedVertex(String source) {
        return vertex(source, "#if 1", "uniform int " + SWITCH + ";\n", SWITCH + " != 0", "1", SWITCH + " == 2 && pt_Emission != 0u");
    }

    public static String switchedFragment(String source, String visible) {
        return fragment(source, "#if 1", "#define PT_BLOOM_DARK\n", visible);
    }

    /**
     * @param open    the line that opens the bloom's code, {@code #if ...}
     * @param declare what else the shader's head needs
     * @param marks   GLSL: whether this draw marks
     * @param inDark  for the preprocessor: whether the place's light is wanted
     * @param ambient GLSL: whether this vertex reads the place's light; without it the place counts as dark
     */
    private static String vertex(String source, String open, String declare, String marks, String inDark, String ambient) {
        if (!isVertex(source)) return source;
        String body = "\n" + open + "\npt_Emission = " + marks + " ? (_material_params & 248u) : 0u;\n#if " + inDark + "\n"
                + BloomShaderText.terrainAmbient(ambient) + "#endif\n#endif";
        String declared = "\n" + open + "\n" + declare + "flat out uint pt_Emission;\n#if " + inDark + "\nout float pt_Ambient;\n#endif\n#endif";
        return afterLine(afterLine(source, source.indexOf(CALL), body), source.indexOf(OUT), declared);
    }

    private static String fragment(String source, String open, String declare, String visible) {
        if (!isFragment(source)) return source;
        int end = BloomShaderText.mainEnd(source, "fragColor");
        if (end < 0) return source;
        boolean renamed = source.contains(NEW_FADE);
        String mark = "\n" + open + """

                if (pt_Emission != 0u) {
                    // bits 5 to 7 say what kind of light it is, bits 3 and 4 how strong (list textures only)
                    uint pt_kind = pt_Emission & 224u;
                    float visible = 1.0;
                %s
                    visible = %s;
                #endif
                """.formatted(renamed ? "#if 1" : "#ifdef USE_FOG",
                renamed ? visible.replace("fadeFactor", "v_fadeFactor") : visible) + BloomShaderText.TERRAIN_MARK + "}\n#endif\n";
        String declared = "\n" + open + "\n" + declare + "flat in uint pt_Emission;\n#ifdef PT_BLOOM_DARK\nin float pt_Ambient;\n#endif\n#endif";
        return afterLine(source.substring(0, end) + mark + source.substring(end), source.indexOf(IN), declared);
    }

    /** {@code added} behind the line {@code at} is in. */
    static String afterLine(String source, int at, String added) {
        int end = source.indexOf('\n', at);
        if (end < 0) end = source.length();
        else if (end > 0 && source.charAt(end - 1) == '\r') end--;
        return source.substring(0, end) + added + source.substring(end);
    }
}
