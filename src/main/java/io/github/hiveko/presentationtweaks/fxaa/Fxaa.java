package io.github.hiveko.presentationtweaks.fxaa;

import java.util.List;

import io.github.hiveko.presentationtweaks.Tweaks;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Anti-aliasing ({@code fxaa}): the jagged edges of the finished world picture are smoothed with FXAA, after the
 * world is drawn and before the HUD, so the HUD and the menus stay sharp. One setting with four values: off, low,
 * medium, high.
 * <p>
 * The levels set how much contrast counts as an edge; a higher level smooths more edges. "High" is what the
 * Vanilla Finest packs ran before, with Hiveko's build of Salt's Anti Aliasing. How strongly fine detail is
 * softened is the same at every level ({@link #SUBPIXEL}), as it is a matter of taste more than of quality. The
 * numbers are NVIDIA's own steps for FXAA 3.11 (its "edge threshold" and "edge threshold min").
 * <p>
 * Nothing runs while an Iris shader pack is in use ({@link ShaderPacks}): the pack draws the scene itself and
 * most packs bring their own anti-aliasing. It works with and without cbbg, see {@code FxaaPostEffect}.
 * <p>
 * Only on Minecraft 26.4 so far ({@code FxaaCompat.AVAILABLE}). Left out while Salt's Anti Aliasing is installed.
 * The shader is the one of Salt's Anti Aliasing (NVIDIA FXAA 3.11); see fxaa-LICENSE.txt in the jar.
 */
public final class Fxaa {
    private static final Logger LOGGER = LoggerFactory.getLogger("Presentation Tweaks");
    public static final int OFF = 0;
    public static final int LOW = 1;
    public static final int MEDIUM = 2;
    public static final int HIGH = 3;
    /** The values of the setting, in the order the settings button steps through them; the index is the level. */
    public static final List<String> VALUES = List.of("off", "low", "medium", "high");
    /** How strongly fine detail is softened (0 to 1), the same at every level. */
    public static final float SUBPIXEL = 0.5F;

    private static boolean shaderPackInUse;

    private Fxaa() {}

    /** The share of the local brightness that a contrast must reach to count as an edge. */
    public static float edgeThreshold(int level) {
        return level >= HIGH ? 0.125F : level == MEDIUM ? 0.166F : 0.250F;
    }

    /** The contrast below which nothing counts as an edge, so dark areas are left alone. */
    public static float minContrast(int level) {
        return level >= HIGH ? 0.0312F : level == MEDIUM ? 0.0625F : 0.0833F;
    }

    /** The level to draw this frame with: the chosen one, or {@link #OFF} while a shader pack is in use. */
    public static int levelToDraw() {
        int level = Tweaks.fxaaLevel();
        if (level == OFF) return OFF;
        boolean pack = ShaderPacks.inUse();
        if (pack != shaderPackInUse) {
            shaderPackInUse = pack;
            LOGGER.info(pack ? "Shader pack in use: FXAA is off until it is switched off"
                    : "No shader pack in use: FXAA runs again");
        }
        return pack ? OFF : level;
    }
}
