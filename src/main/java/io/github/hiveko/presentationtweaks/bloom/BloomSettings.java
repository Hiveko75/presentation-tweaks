package io.github.hiveko.presentationtweaks.bloom;

import io.github.hiveko.presentationtweaks.TweaksSettings;
import io.github.hiveko.presentationtweaks.halo.SkyHalo;
import net.fabricmc.loader.api.FabricLoader;

/** Only the Sodium builds for which the packed material/terrain interfaces were audited ({@link #SODIUM}). */
public final class BloomSettings {
    public static final String KEY = "bloom_strength";
    /**
     * The slider's value while the settings file has none: 50. (Hiveko, 28 December: "the default should be 50%";
     * it was 0, off, from the time the bloom was an experiment on a branch.) It only does anything on the
     * supported set-up, see {@link #available}. Also the value the settings file is given for the key the first
     * time the game starts ({@code Tweaks.defaultValue}).
     */
    public static final String DEFAULT = "50";
    /**
     * Up to this value the slider raises the glow's brightness, from nothing to full. Above it the brightness stays
     * and the glow reaches wider. (Hiveko, 27 Dec: a bigger number should mean a bigger halo, not a burnt-out one.)
     */
    private static final int FULL_BRIGHTNESS_AT = 25;
    /** The setting as the slider shows it, 0 (off) to 100. The settings file holds this number. */
    private static volatile int percent = 0;
    // Installed by the bloom mixin only on supported clients. Never capture a world or render target.
    private static volatile Runnable prepareBloom, prepareSky;

    static void whenEnabled(Runnable all, Runnable sky) {
        prepareBloom = all;
        prepareSky = sky;
    }

    /**
     * The switch for the dots of far lights. On: a light beyond about 60 blocks, where the wide glow has faded out, is
     * a small bright dot. Off: it does not glow at all.
     */
    public static final String FAR_KEY = "bloom_distant_lights";
    private static volatile boolean distantLights = true;
    public static boolean distantLights() { return distantLights; }
    /** The switch for the glow of the sun and the moon. Off: they are drawn by the game's own shader, without a mark. */
    public static final String SKY_KEY = "bloom_sun_moon";
    private static volatile boolean sunAndMoon = true;
    public static boolean sunAndMoon() { return sunAndMoon; }
    /** Whether the sun and the moon are marked for the glow: the sun and moon halo takes its place while that is on. */
    public static boolean marksSky() { return sunAndMoon && !SkyHalo.replacesBloom(); }

    /** Only the sun and moon switch, or the halo's, changed. Never recompile terrain on this path. */
    public static void skyEnabled() {
        Runnable action = prepareSky;
        if (percent > 0 && marksSky() && action != null) action.run();
    }

    /**
     * The switch for glowing only where it is dark. On: a light glows fully in a cave, at night and in a dim room,
     * and not at all in open daylight. Off: it glows the same everywhere. The sun and the moon are not affected.
     */
    public static final String DARK_KEY = "bloom_dark_only";
    private static volatile boolean onlyInTheDark = true;
    public static boolean onlyInTheDark() { return onlyInTheDark; }
    /**
     * The switch for items that are light sources: a torch or a lantern in the hand, dropped on the ground or in an
     * item frame glows. Off: items are drawn by the game's own shader, without a mark.
     */
    public static final String ITEMS_KEY = "bloom_items";
    private static volatile boolean items = true;
    public static boolean items() { return items; }
    /**
     * The switch "Mobs": the glowing parts of mobs (spider and enderman eyes, a pack's emissive mob textures). A
     * pack's textures also need {@link #packTextures}.
     */
    public static final String CREATURES_KEY = "bloom_creatures";
    private static volatile boolean creatures = true;
    public static boolean creatures() { return creatures; }
    /** The switch for glowing particles (flames, sparks, fireflies). Off: particles are drawn by the game's own pipelines. */
    public static final String PARTICLES_KEY = "bloom_particles";
    private static volatile boolean particles = true;
    public static boolean particles() { return particles; }
    /**
     * The switch "Emissive resource packs": the glow textures of resource packs, on blocks (Continuity's emissive
     * textures, such as glowing ores) and on mobs (through Entity Texture Features). On: every emissive face glows.
     * Off: an emissive face glows only on a block that gives light itself, or with one of the game's own emissive
     * textures, and no pack's mob texture glows. For blocks it is read while chunk meshes are built, so the world is
     * drawn again when it changes.
     */
    public static final String PACK_KEY = "bloom_pack_textures";
    private static volatile boolean packTextures = true;
    public static boolean packTextures() { return packTextures; }
    /**
     * A test setting, not on the settings screen: which blur chain builds the glow. It is read from a line added to
     * the settings file by hand, {@code bloom_filter_test=...}. 0: the chain as it was. 1: the halving passes
     * without the gap that made the glow lean with a light's position. 2: also the wide level read softly in the
     * combine. 3: also the softer first blur. 4: the three coarse levels read with a curve in the combine. 5: also
     * a bell-shaped first blur. 6 (when the line is missing): also a wider collecting step and a curved final read.
     * Two values with a comma, like {@code 0,6}, show the first in the left half of the screen and the second in the
     * right half, with a line between them; 9 is short for 0,6. See bloom_blur.fsh and BLOOM-REVIEW.md points 44, 45.
     */
    public static final String FILTER_KEY = "bloom_filter_test";
    static final int NEWEST_FILTER = 6;
    private static volatile int filterLeft = NEWEST_FILTER;
    private static volatile int filterRight = NEWEST_FILTER;
    public static float filterLeft() { return filterLeft; }
    public static float filterRight() { return filterRight; }
    public static boolean filterSplit() { return filterLeft != filterRight; }
    /** The chains of the left and of the right half; anything that is not understood counts as the newest chain. */
    static int[] parseFilter(String raw) {
        String text = raw == null ? "" : raw.trim();
        if (text.equals("9")) return new int[] {0, NEWEST_FILTER};
        String[] parts = text.split(",", -1);
        if (parts.length > 2) return new int[] {NEWEST_FILTER, NEWEST_FILTER};
        int[] out = new int[2];
        for (int k = 0; k < 2; k++) {
            int v;
            try {
                v = Integer.parseInt(parts[Math.min(k, parts.length - 1)].trim());
            } catch (RuntimeException ignored) { v = NEWEST_FILTER; }
            out[k] = v >= 0 && v <= NEWEST_FILTER ? v : NEWEST_FILTER;
        }
        return out;
    }
    /** The slider moved and the file does not have the value yet. */
    private static volatile boolean unsaved = false;
    /** The last try to write the file failed; what the settings hold in memory may then already be the new value. */
    private static volatile boolean writeFailed = false;
    /**
     * Minecraft version, and the Sodium builds for it: the ones the packs have and the checked releases after them.
     * Set before {@link #SUPPORTED}, which reads it.
     */
    private static final java.util.Map<String, java.util.Set<String>> SODIUM = java.util.Map.of(
            "1.21.1", java.util.Set.of("0.8.13+mc1.21.1", "0.8.14+mc1.21.1", "0.8.15+mc1.21.1"),
            "1.21.11", java.util.Set.of("0.8.12+mc1.21.11", "0.8.14+mc1.21.11", "0.8.15+mc1.21.11"),
            "26.1.2", java.util.Set.of("0.9.1+mc26.1.2", "0.9.2+mc26.1.2", "0.9.4+mc26.1.2"),
            "26.2", java.util.Set.of("0.9.1+mc26.2", "0.9.2+mc26.2", "0.9.4+mc26.2"),
            "26.3", java.util.Set.of("0.9.2+mc26.3", "0.9.3-beta.1+mc26.3", "0.9.3+mc26.3", "0.9.4+mc26.3"),
            "26.4", java.util.Set.of("0.9.4+mc26.4"),
            "26.4.1", java.util.Set.of("0.9.4+mc26.4"));
    private static final boolean SUPPORTED = supported();
    private BloomSettings() {}

    private static boolean supported() {
        var loader = FabricLoader.getInstance();
        String mc = loader.getModContainer("minecraft").map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("");
        String sodium = loader.getModContainer("sodium").map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("");
        // Continuity is not asked for (it was until 29 December 2026): the list of light sources is this mod's
        // own, and Sodium writes every block face through the one method that is hooked, with or without it. Only
        // a resource pack's glow textures on blocks need Continuity, which is what flags those faces as emissive.
        return loader.isModLoaded("cbbg") && SODIUM.getOrDefault(mc, java.util.Set.of()).contains(sodium);
    }
    public static boolean available() { return SUPPORTED; }
    /** How bright the glow is, 0 (off) to 1: the factor the resolve shader multiplies it with. */
    public static float strength() { return Math.min(1f, percent / (float) FULL_BRIGHTNESS_AT); }
    /** How wide the glow reaches, 0 (as the first test build) to 1 (the two widest levels fully in). */
    public static float size() {
        return Math.max(0f, Math.min(1f, (percent - FULL_BRIGHTNESS_AT) / (float) (100 - FULL_BRIGHTNESS_AT)));
    }
    public static int percent() { return percent; }
    /**
     * Reads the value from the settings file. Another switch on the same screen reads all settings again when it is
     * clicked; a slider value that is not in the file yet is written first, so it is not lost.
     */
    public static void reload() {
        distantLights = !"false".equalsIgnoreCase(TweaksSettings.get(FAR_KEY, "true").trim());
        sunAndMoon = !"false".equalsIgnoreCase(TweaksSettings.get(SKY_KEY, "true").trim());
        onlyInTheDark = !"false".equalsIgnoreCase(TweaksSettings.get(DARK_KEY, "true").trim());
        items = !"false".equalsIgnoreCase(TweaksSettings.get(ITEMS_KEY, "true").trim());
        creatures = !"false".equalsIgnoreCase(TweaksSettings.get(CREATURES_KEY, "true").trim());
        particles = !"false".equalsIgnoreCase(TweaksSettings.get(PARTICLES_KEY, "true").trim());
        packTextures = !"false".equalsIgnoreCase(TweaksSettings.get(PACK_KEY, "true").trim());
        int[] filter = parseFilter(TweaksSettings.get(FILTER_KEY, Integer.toString(NEWEST_FILTER)));
        filterLeft = filter[0];
        filterRight = filter[1];
        if (unsaved) save();
        else percent = parse(TweaksSettings.get(KEY, DEFAULT));
    }
    public static int parse(String raw) {
        try {
            String text = raw.trim();
            float v = Float.parseFloat(text);
            if (!Float.isFinite(v)) return 0;
            // The first test builds wrote a factor with a decimal point, 0.25 to 2.0, where 1.0 was what 25% is now.
            if (text.indexOf('.') >= 0 && v <= 2f) v *= FULL_BRIGHTNESS_AT;
            return Math.max(0, Math.min(Math.round(v), 100));
        } catch (RuntimeException ignored) { return 0; }
    }
    /** Used at once, not yet written to the settings file ({@link #save}): a slider calls this while it is dragged. */
    public static void set(int value) {
        boolean wasOff = percent == 0;
        percent = Math.max(0, Math.min(value, 100));
        unsaved = true;
        if (wasOff && percent > 0) {
            Runnable prepare = prepareBloom;
            if (prepare != null) prepare.run();
        }
    }
    /**
     * Writes the value to the settings file if it differs from what the file has. When the file cannot be written
     * the value stays pending and is tried again at the next save; until then it is used from memory, and a reload
     * does not replace it with the file's old value.
     */
    public static void save() {
        if (!unsaved) return;
        String value = Integer.toString(percent);
        // compared with the default while the file has no value, so a slider set to 0 (off) is written
        if (!writeFailed && value.equals(TweaksSettings.get(KEY, DEFAULT).trim())) { unsaved = false; return; }
        writeFailed = !TweaksSettings.set(KEY, value);
        unsaved = writeFailed;
    }
}
