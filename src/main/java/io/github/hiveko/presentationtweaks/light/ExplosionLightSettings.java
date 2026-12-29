package io.github.hiveko.presentationtweaks.light;

import io.github.hiveko.presentationtweaks.TweaksSettings;
import net.fabricmc.loader.api.FabricLoader;

/**
 * The explosion light's switch. The light itself is made by LambDynamicLights: this mod only tells it where
 * a big explosion happened and how bright the light is from tick to tick. Written for Minecraft 26.3 and 26.4,
 * where it was read against LambDynamicLights 4.13.1 and 4.14.1.
 */
public final class ExplosionLightSettings {
    /** A big explosion lights up its surroundings for a moment. */
    public static final String KEY = "explosion_light";
    /** The mod that makes the light, by the name players know it. */
    public static final String MOD_NAME = "LambDynamicLights";

    private static final boolean VERSION = version();
    private static final boolean MOD = FabricLoader.getInstance().isModLoaded("lambdynlights");
    private static volatile boolean on = true;

    private ExplosionLightSettings() {}

    private static boolean version() {
        String mc = FabricLoader.getInstance().getModContainer("minecraft")
                .map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("");
        return mc.equals("26.3") || mc.equals("26.4") || mc.equals("26.4.1");
    }

    /** Whether this Minecraft version has the explosion light at all. */
    public static boolean versionSupported() { return VERSION; }
    /** Whether the light can work in this game: a supported version, with LambDynamicLights installed. */
    public static boolean available() { return VERSION && MOD; }
    public static boolean on() { return on; }

    public static void reload() {
        on = !"false".equalsIgnoreCase(TweaksSettings.get(KEY, "true").trim());
    }
}
