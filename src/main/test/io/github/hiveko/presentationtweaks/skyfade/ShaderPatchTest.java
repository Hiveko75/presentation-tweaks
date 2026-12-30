package io.github.hiveko.presentationtweaks.skyfade;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mockStatic;

import io.github.hiveko.presentationtweaks.skyfade.config.SkyFadeConfig;
import org.junit.jupiter.api.Test;

class ShaderPatchTest {
    private static void assertFogOutput(String out, String fog, String statement) {
        if (TWO.equals(fog)) {
            assertTrue(out.contains(statement + TWO + "\n} else {"));
            assertTrue(out.endsWith(statement + "sf_color;\n}\n// end"));
        } else {
            assertTrue(out.endsWith(statement + "_linearFog(color, dist, sf_fog, sf_start, end);\n// end"));
        }
    }

    private static final String TEXTURE = "uniform sampler2D u_BlockTex;\n";
    private static final String ONE = "_linearFog(color, dist, fog, start, end);";
    private static final String TWO = "_linearFog(color, dist, fog, env, render, fade);";

    @Test
    void leavesPacksWithUnrecognisedShadersAlone() {
        assertNull(ShaderPatch.apply(null));
        assertFalse(ShaderPatch.isTerrainFragment(null));
        assertFalse(ShaderPatch.isTerrainFragment(TWO));
        assertFalse(ShaderPatch.isTerrainFragment(TEXTURE));
        assertFalse(ShaderPatch.isTerrainFragment(TEXTURE + TWO));
        assertTrue(ShaderPatch.isTerrainFragment(TEXTURE + "fragColor = " + TWO));
        for (String source : new String[] {TWO, TEXTURE, TEXTURE + "return other();", "uniform sampler2D sf_Sky;"}) {
            assertSame(source, ShaderPatch.apply(source));
        }
    }

    @Test
    void preservesReturnAndAssignmentForBothFogLayouts() {
        try (var config = mockStatic(SkyFadeConfig.class)) {
            for (int mode = 0; mode <= 2; mode++) {
                config.when(SkyFadeConfig::cloudsThroughFadeActive).thenReturn(mode != 0);
                config.when(SkyFadeConfig::thickFogBlendActive).thenReturn(mode == 1);
                config.when(SkyFadeConfig::cloudsSmoothActive).thenReturn(mode == 2);
                for (String fog : new String[] {ONE, TWO}) {
                    for (String statement : new String[] {"return ", "fragColor = "}) {
                        for (boolean legacy : new boolean[] {false, true}) {
                            config.when(SkyFadeConfig::fadeWidth).thenReturn(legacy ? 0 : 16);
                            String header = legacy ? "" : "float v_fadeFactor;\n";
                            String source = header + TEXTURE + statement + fog + "\n// end";
                            String out = ShaderPatch.apply(source, legacy);
                            assertTrue(out.startsWith(header + TEXTURE + "uniform sampler2D sf_Sky;"));
                            assertTrue(out.endsWith("\n// end"));
                            assertFogOutput(out, fog, statement);
                            assertEquals(!legacy, out.contains(" - 16.0)"));
                            assertEquals(mode != 0, out.contains("discard;"));
                            assertEquals(mode == 2, out.contains("uniform sampler2D sf_CloudsDepth;"));
                            if (mode == 2) {
                                assertTrue(out.contains(legacy ? "step(depth, texelFetch" : "step(texelFetch"));
                            }
                            assertSame(out, ShaderPatch.apply(out));
                        }
                    }
                }
            }
        }
    }
}
