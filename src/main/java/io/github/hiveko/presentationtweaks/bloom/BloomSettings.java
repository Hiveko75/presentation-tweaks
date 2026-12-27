package io.github.hiveko.presentationtweaks.bloom;

import io.github.hiveko.presentationtweaks.TweaksSettings;
import net.fabricmc.loader.api.FabricLoader;

/** Opt-in: only the two Sodium builds for which the packed material/terrain interfaces were audited. */
public final class BloomSettings {
    public static final String KEY = "bloom_strength";
    private static volatile float strength;
    private static final boolean SUPPORTED = supported();
    private BloomSettings() {}

    private static boolean supported() {
        var loader = FabricLoader.getInstance();
        String mc = loader.getModContainer("minecraft").map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("");
        String sodium = loader.getModContainer("sodium").map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("");
        return loader.isModLoaded("continuity") && loader.isModLoaded("cbbg")
                && ((mc.equals("26.3") && sodium.equals("0.9.3-beta.1+mc26.3"))
                || ((mc.equals("26.4") || mc.equals("26.4.1")) && sodium.equals("0.9.4+mc26.4")));
    }
    public static boolean available() { return SUPPORTED; }
    public static float strength() { return strength; }
    public static void reload() { strength = parse(TweaksSettings.get(KEY, "0")); }
    public static float parse(String raw) {
        try {
            float v = Float.parseFloat(raw.trim());
            return Float.isFinite(v) ? Math.max(0f, Math.min(v, 2f)) : 0f;
        } catch (RuntimeException ignored) { return 0f; }
    }
    public static void cycle() {
        float next = strength >= 2f ? 0f : Math.min(2f, (float) Math.floor(strength * 4f + 1f) / 4f);
        TweaksSettings.set(KEY, Float.toString(next));
        reload();
    }
}
