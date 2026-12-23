package io.github.hiveko.presentationtweaks.sky;

import io.github.hiveko.presentationtweaks.Tweaks;
import io.github.hiveko.presentationtweaks.fxaa.ShaderPacks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

/**
 * {@code sun_in_rain}: in rain the sun stays faintly visible instead of disappearing.
 * <p>
 * The game draws the sun and the moon with one shared strength, 1 in clear weather and 0 in full rain. That number is
 * raised to {@link #LEFT} while it only rains and the sun is up; the more it thunders, the less of it is left. The
 * moon stands opposite the sun, so it is below the horizon whenever the number is raised, and in rain at night it
 * stays hidden as before.
 * <p>
 * Off while a shader pack is in use: those draw their own sun.
 */
public final class SunInRain {
    /** How strongly the sun is drawn in full rain (1 = as in clear weather). */
    private static final float LEFT = 0.15F;
    /** The sun's height (sine of the angle above the horizon) where this starts and where it is complete. */
    private static final float LOW = 0.02F;
    private static final float HIGH = 0.2F;

    private SunInRain() {}

    /**
     * The strength to draw the sun and the moon with.
     *
     * @param strength  the game's own, 1 minus the rain level
     * @param sunHeight the sine of the sun's angle above the horizon
     */
    public static float strength(float strength, float sunHeight) {
        if (strength >= LEFT || sunHeight <= LOW || !Tweaks.sunInRain()) return strength;
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || ShaderPacks.inUse()) return strength;
        float up = Math.min(1.0F, (sunHeight - LOW) / (HIGH - LOW));
        float noThunder = 1.0F - Math.min(1.0F, Math.max(0.0F, level.getThunderLevel(1.0F)));
        return Math.max(strength, LEFT * up * noThunder);
    }
}
