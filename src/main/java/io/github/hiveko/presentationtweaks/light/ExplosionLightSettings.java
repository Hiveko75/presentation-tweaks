package io.github.hiveko.presentationtweaks.light;

import io.github.hiveko.presentationtweaks.TweaksSettings;
import net.fabricmc.loader.api.FabricLoader;

/**
 * The explosion light's switch. The light itself is made by LambDynamicLights: this mod only tells it where
 * a big explosion happened and how bright the light is from tick to tick. In every Minecraft version of this mod;
 * read against LambDynamicLights 4.8.12 (1.21.1), 4.9.1, 4.11.3, 4.12.5, 4.13.1 and 4.14.1 (26.4).
 */
public final class ExplosionLightSettings {
    /** A big explosion lights up its surroundings for a moment. */
    public static final String KEY = "explosion_light";
    /** The mod that makes the light, by the name players know it. */
    public static final String MOD_NAME = "LambDynamicLights";

    private static final boolean MOD = FabricLoader.getInstance().isModLoaded("lambdynlights");
    private static volatile boolean on = true;

    private ExplosionLightSettings() {}

    /** Whether the light can work in this game: only with LambDynamicLights installed. */
    public static boolean available() { return MOD; }
    public static boolean on() { return on; }

    public static void reload() {
        on = !"false".equalsIgnoreCase(TweaksSettings.get(KEY, "true").trim());
    }
}
