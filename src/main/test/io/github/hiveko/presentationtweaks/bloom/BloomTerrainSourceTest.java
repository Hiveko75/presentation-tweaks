package io.github.hiveko.presentationtweaks.bloom;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/** The bloom's code in Sodium's terrain shader on Minecraft 1.21.1 to 26.2; the texts have Sodium's own places. */
class BloomTerrainSourceTest {
    private static final String VERTEX = """
            #version 330 core
            out vec4 v_Color;
            out vec2 v_TexCoord;
            uniform sampler2D u_LightTex;
            void main() {
                _vert_init();
                v_TexCoord = _vert_tex_diffuse_coord;
            }
            """;
    private static final String FRAGMENT = """
            #version 330 core
            in vec2 v_TexCoord;
            uniform sampler2D u_BlockTex;
            out vec4 fragColor;
            void main() {
                fragColor = texture(u_BlockTex, v_TexCoord);
            }
            """;

    @Test
    void addsTheMarkToBothStagesOfOneProgram() {
        String vertex = BloomTerrainSource.switchedVertex(VERTEX);
        order(vertex, "out vec2 v_TexCoord;", "uniform int pt_Bloom;", "flat out uint pt_Emission;", "_vert_init();",
                "pt_Emission = pt_Bloom != 0", "pt_Bloom == 2 && pt_Emission != 0u");
        String fragment = BloomTerrainSource.switchedFragment(FRAGMENT, BloomTerrainSource.ONE_FOG);
        order(fragment, "in vec2 v_TexCoord;", "flat in uint pt_Emission;", "in float pt_Ambient;",
                "fragColor = texture", "if (pt_Emission != 0u)", "u_FogStart");
        assertFalse(fragment.contains("PT_BLOOM\n"));
    }

    @Test
    void keepsTheCodeBehindDefinesWhereEachVariantHasItsOwnPipeline() {
        String vertex = BloomTerrainSource.vertex(VERTEX);
        order(vertex, "#ifdef PT_BLOOM", "flat out uint pt_Emission;", "defined(PT_BLOOM_DARK)", "_vert_init();");
        assertFalse(vertex.contains(BloomTerrainSource.SWITCH));
        String fragment = BloomTerrainSource.fragment(FRAGMENT, BloomTerrainSource.TWO_FOGS);
        order(fragment, "#ifdef PT_BLOOM", "flat in uint pt_Emission;", "fragColor = texture", "total_fog_value");
        assertEquals(count(fragment, "#if"), count(fragment, "#endif"));
        assertEquals(count(vertex, "#if"), count(vertex, "#endif"));
    }

    /** Sodium 0.9.4 for 26.1.2 and 26.2 renamed its fade-in value; on 26.2 it also dropped the define around its fog. */
    @Test
    void usesTheFadeInValueUnderTheNameTheShaderHas() {
        String renamed = FRAGMENT.replace("in vec2 v_TexCoord;", "in vec2 v_TexCoord;\nin float v_fadeFactor;");
        for (String fragment : new String[] {BloomTerrainSource.fragment(renamed, BloomTerrainSource.TWO_FOGS),
                BloomTerrainSource.switchedFragment(renamed, BloomTerrainSource.TWO_FOGS)}) {
            order(fragment, "pt_kind", "#if 1", "min(v_fadeFactor, 1.0 - total_fog_value", "#endif");
            assertFalse(fragment.contains("USE_FOG"));
            assertFalse(fragment.contains("(fadeFactor"));
        }
        String before = BloomTerrainSource.fragment(FRAGMENT, BloomTerrainSource.TWO_FOGS);
        order(before, "pt_kind", "#ifdef USE_FOG", "min(fadeFactor, 1.0 - total_fog_value", "#endif");
        assertFalse(before.contains("v_fadeFactor"));
    }

    @Test
    void handsBackEverySourceItDoesNotKnow() {
        assertNull(BloomTerrainSource.vertex(null));
        assertNull(BloomTerrainSource.fragment(null, "1.0"));
        for (String place : new String[] {"_vert_init();", "out vec2 v_TexCoord;", "u_LightTex"}) {
            String other = VERTEX.replace(place, "");
            assertSame(other, BloomTerrainSource.switchedVertex(other));
        }
        for (String place : new String[] {"in vec2 v_TexCoord;", "u_BlockTex", "fragColor"}) {
            String other = FRAGMENT.replace(place, "");
            assertSame(other, BloomTerrainSource.switchedFragment(other, "1.0"));
        }
        assertFalse(BloomTerrainSource.isFragment(VERTEX));
        assertFalse(BloomTerrainSource.isVertex(FRAGMENT));
    }

    @Test
    void keepsWindowsLineEnds() {
        assertEquals("a;added\r\nb", BloomTerrainSource.afterLine("a;\r\nb", 0, "added"));
        assertEquals("a;added", BloomTerrainSource.afterLine("a;", 0, "added"));
    }

    private static int count(String text, String part) { return text.split(java.util.regex.Pattern.quote(part), -1).length - 1; }

    private static void order(String text, String... parts) {
        int at = 0;
        for (String part : parts) {
            int next = text.indexOf(part, at);
            assertTrue(next >= 0, () -> "Missing or misplaced: " + part + " in\n" + text);
            at = next;
        }
    }
}
