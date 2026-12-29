package io.github.hiveko.presentationtweaks.bloom;

import static org.junit.jupiter.api.Assertions.*;

import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;

class BloomShaderTest {
    @Test
    void publishesOnlyTheInstalledShaderSet() {
        Object first = new Object();
        Object next = new Object();
        BloomShaderGate.installed();
        BloomShaderGate.result(first, BloomShaderGate.ITEM_VERTEX, true);
        BloomShaderGate.candidate(first);
        assertFalse(BloomShaderGate.itemVertex());
        BloomShaderGate.installed();
        assertTrue(BloomShaderGate.itemVertex());
        BloomShaderGate.result(first, BloomShaderGate.PARTICLE_FRAGMENT, true);
        assertFalse(BloomShaderGate.particles());
        BloomShaderGate.result(first, BloomShaderGate.PARTICLE_VERTEX, true);
        assertTrue(BloomShaderGate.particles());
        BloomShaderGate.result(first, BloomShaderGate.PARTICLE_FRAGMENT, false);
        assertFalse(BloomShaderGate.particles());
        BloomShaderGate.candidate(next);
        assertTrue(BloomShaderGate.itemVertex());
        BloomShaderGate.installed();
        assertFalse(BloomShaderGate.itemVertex());
        BloomShaderGate.result(first, BloomShaderGate.ITEM_VERTEX, true);
        assertFalse(BloomShaderGate.itemVertex());
    }

    @Test
    void patchesOnlyCompleteStagePairs() {
        String output = "fragColor = calculateFinalColor(color);";
        check(BloomShaderSource::vertex, "layout(location = 1) out vec2 v_TexCoord;", "_vert_init();", "pt_Emission");
        String frag = "layout(location = 1) in vec2 v_TexCoord;";
        check(BloomShaderSource::fragment, frag, output, "pt_Emission");
        String always = BloomShaderSource.fragment("float v_fadeFactor;\n" + frag + "\n" + output);
        assertFalse(always.contains("defined(PT_BLOOM_ALWAYS_FOG)"));
        check(BloomShaderSource::itemVertex, "layout(location = 5) out vec2 texCoord0;",
                "lightMapColor = sample_lightmap(Sampler2, UV2);", "pt_ItemAmbient");
        check(BloomShaderSource::particleVertex, "layout(location = 3) out vec4 vertexColor;",
                "vertexColor = Color * sample_lightmap(Sampler2, UV2);", "pt_ParticleAmbient");
        check(BloomShaderSource::particleFragment, "layout(location = 3) in vec4 vertexColor;", output, "pt_ParticleAmbient");
    }

    private static void check(UnaryOperator<String> patch, String declaration, String statement, String expected) {
        assertNull(patch.apply(null));
        assertSame(declaration, patch.apply(declaration));
        assertSame(statement, patch.apply(statement));
        String source = declaration + "\n" + statement;
        String result = patch.apply(source);
        assertTrue(result.contains(expected));
        assertTrue(result.contains(declaration));
    }
}
