package io.github.hiveko.presentationtweaks.bloom;

import io.github.hiveko.presentationtweaks.TweaksSettings;
import net.fabricmc.loader.api.FabricLoader;

/** Opt-in: only the two Sodium builds for which the packed material/terrain interfaces were audited. */
public final class BloomSettings {
    public static final String KEY = "bloom_strength";
    /**
     * How strong the slider's 100% is, as a multiple of the glow the shaders add at strength 1. The first test build
     * had a button from 25% to 200% of that; the slider's top is one and a half times that old top.
     */
    private static final float FULL = 3f;
    /** The setting as the slider shows it, 0 (off) to 100. The settings file holds this number. */
    private static volatile int percent;
    /** The slider moved and the file does not have the value yet. */
    private static volatile boolean unsaved;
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
    /** The factor the resolve shader multiplies the glow with. 0 = off. */
    public static float strength() { return percent / 100f * FULL; }
    public static int percent() { return percent; }
    /**
     * Reads the value from the settings file. Another switch on the same screen reads all settings again when it is
     * clicked; a slider value that is not in the file yet is written first, so it is not lost.
     */
    public static void reload() {
        if (unsaved) save();
        else percent = parse(TweaksSettings.get(KEY, "0"));
    }
    public static int parse(String raw) {
        try {
            float v = Float.parseFloat(raw.trim());
            return Float.isFinite(v) ? Math.max(0, Math.min(Math.round(v), 100)) : 0;
        } catch (RuntimeException ignored) { return 0; }
    }
    /** Used at once, not yet written to the settings file ({@link #save}): a slider calls this while it is dragged. */
    public static void set(int value) {
        percent = Math.max(0, Math.min(value, 100));
        unsaved = true;
    }
    /** Writes the value to the settings file if it differs from what the file has. */
    public static void save() {
        if (!unsaved) return;
        unsaved = false;
        if (parse(TweaksSettings.get(KEY, "0")) != percent) TweaksSettings.set(KEY, Integer.toString(percent));
    }
}
