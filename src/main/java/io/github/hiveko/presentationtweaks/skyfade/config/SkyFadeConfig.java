package io.github.hiveko.presentationtweaks.skyfade.config;

import java.util.List;
import java.util.Map;

import io.github.hiveko.presentationtweaks.Tweaks;
import io.github.hiveko.presentationtweaks.TweaksSettings;
import io.github.hiveko.presentationtweaks.skyfade.SkyFade;

/**
 * The sky fade's settings, in config/presentation-tweaks.properties, each with {@code sky_fade_} before its name. They
 * count only while the switch {@code sky_fade} is on. A value set for the separate Sky Fade mod
 * (config/sky-fade.properties, the names without {@code sky_fade_}; {@code sky_fade_width} was {@code fade_width}) is
 * taken over once, when this file does not name the setting yet.
 *
 * <p>{@code sky_fade_width}: how many blocks before the edge of the render distance the fade into the sky
 * starts: 1 to 32, 8 at first; the settings screen offers 8, 16, 24 and 32. Until 29 December 2026 the value went up
 * to 64, and 0 stood for the game's own render distance fog (a tenth of the render distance); a file that still has
 * 0 is read as 8, one with more than 32 as 32 (Hiveko: "it should go to 2 chunks only", shown in blocks). The value
 * is built into Sodium's terrain shader, so a change counts after the shaders are made again (a resource reload,
 * done by the settings screen).
 *
 * <p>{@code sky_fade_horizon_cover} (true/false): the sky below the horizon is covered in the fog colour, so sun,
 * moon and stars do not show there. Only in the jars that draw into the sky
 * ({@link io.github.hiveko.presentationtweaks.skyfade.SkyFade#skyExtras()}); it counts at once.
 *
 * <p>{@code sky_fade_thick_fog_blend} (true/false): where the normal fog (rain, a foggy biome, water, another
 * mod's fog) hides terrain almost completely, its last tenth fades into the sky instead of the flat
 * fog colour. Only together with the horizon cover ({@link #thickFogBlendActive()}), because under
 * water the cover is what keeps the real sky out of that picture. Built into the terrain shader like
 * the fade width.
 *
 * <p>{@code sky_fade_voxy_keep_distant_terrain} (true/false; jars with the Voxy hook): Voxy keeps drawing its
 * distant terrain when the normal fog ends inside the render distance. {@code sky_fade_voxy_pause}
 * (auto/always/never): whether the terrain fade pauses with Voxy: while Voxy is drawing (auto), whenever
 * Voxy is installed (always), or not at all (never). {@code sky_fade_sodium_fog_occlusion_off}
 * (true/false) skips Sodium's fog occlusion during the terrain fade. Voxy needs this even when the fade
 * is paused or off. Neither case changes Sodium's saved preference.
 */
public final class SkyFadeConfig {
    /** The widest fade: 2 chunks. The slider goes in half chunks (8 blocks). */
    public static final int MAX_BLOCKS = 32;
    public static final int STEP_BLOCKS = 8;
    /** The width at first, and what an old file's 0 ("the game's own") is read as. */
    public static final int DEFAULT_BLOCKS = 8;
    private static final String PREFIX = "sky_fade_";
    private static final String WIDTH = "sky_fade_width";
    private static final String COVER = "sky_fade_horizon_cover";
    private static final String THICK_FOG = "sky_fade_thick_fog_blend";
    private static final String CLOUDS = "sky_fade_clouds_through_fade";
    private static final String OCCLUSION = "sky_fade_sodium_fog_occlusion_off";
    private static final String VOXY_TERRAIN = "sky_fade_voxy_keep_distant_terrain";
    private static final String VOXY_PAUSE = "sky_fade_voxy_pause";
    private static final String DH_FOG = "sky_fade_dh_biome_fog";
    private static final String DH_FOG_MAX = "sky_fade_dh_biome_fog_max";
    /** The settings in the order they are written to the file. */
    public static final List<String> KEYS = List.of(WIDTH, COVER, THICK_FOG, CLOUDS, OCCLUSION, VOXY_TERRAIN,
            VOXY_PAUSE, DH_FOG, DH_FOG_MAX);
    /** What a setting starts with where that is not {@code true}. */
    private static final Map<String, String> DEFAULTS = Map.of(WIDTH, "8", CLOUDS, "smooth", VOXY_PAUSE, "auto",
            DH_FOG, "false", DH_FOG_MAX, "1");

    /** -1 until the settings were read. */
    private static volatile int fadeWidth = -1;
    private static boolean horizonCover = true;
    private static boolean thickFogBlend = true;
    private static boolean voxyKeepTerrain = true;
    /** {@link #VOXY_PAUSE_AUTO}, {@link #VOXY_PAUSE_ALWAYS} or {@link #VOXY_PAUSE_NEVER}. */
    private static int voxyPause = 0;
    public static final int VOXY_PAUSE_AUTO = 0;
    public static final int VOXY_PAUSE_ALWAYS = 1;
    public static final int VOXY_PAUSE_NEVER = 2;
    private static final String[] VOXY_PAUSE_NAMES = {"auto", "always", "never"};
    private static boolean sodiumFogOcclusionOff = true;
    private static boolean dhBiomeFog = false;
    private static float dhBiomeFogMax = 1f;
    /** {@link #CLOUDS_OFF}, {@link #CLOUDS_PATTERN} or {@link #CLOUDS_SMOOTH}. */
    private static int cloudsMode = 2;
    public static final int CLOUDS_OFF = 0;
    public static final int CLOUDS_PATTERN = 1;
    public static final int CLOUDS_SMOOTH = 2;
    private static final String[] CLOUDS_NAMES = {"off", "pattern", "smooth"};

    private SkyFadeConfig() {}

    /** The fade width in blocks, 1 to {@link #MAX_BLOCKS}. */
    public static int fadeWidth() {
        if (fadeWidth < 0) Tweaks.reload();
        return fadeWidth;
    }

    public static void setFadeWidth(int blocks) {
        fadeWidth = Math.max(1, Math.min(MAX_BLOCKS, blocks));
        TweaksSettings.set(WIDTH, Integer.toString(fadeWidth));
    }

    public static boolean horizonCover() {
        if (fadeWidth < 0) Tweaks.reload();
        return horizonCover;
    }

    public static void setHorizonCover(boolean on) {
        if (fadeWidth < 0) Tweaks.reload();
        horizonCover = on;
        TweaksSettings.set(COVER, Boolean.toString(on));
    }

    public static boolean thickFogBlend() {
        if (fadeWidth < 0) Tweaks.reload();
        return thickFogBlend;
    }

    public static void setThickFogBlend(boolean on) {
        if (fadeWidth < 0) Tweaks.reload();
        thickFogBlend = on;
        TweaksSettings.set(THICK_FOG, Boolean.toString(on));
    }

    /** True when the thick fog blend is built into the terrain shader: switched on, in a jar with the horizon cover, cover on. */
    public static boolean thickFogBlendActive() {
        return io.github.hiveko.presentationtweaks.skyfade.SkyFade.fullExtras() && thickFogBlend() && horizonCover();
    }

    /** False while the sky fade is off, like {@link #sodiumFogOcclusionOff} and {@link #dhBiomeFog}: other mods' code asks. */
    public static boolean voxyKeepTerrain() {
        if (fadeWidth < 0) Tweaks.reload();
        return Tweaks.skyFade() && voxyKeepTerrain;
    }

    /**
     * What is set, whether the sky fade is on or not: for the settings screen. Its rows show and switch the setting
     * itself. With the getter above, a row that is clicked while the switch is still off (the slider was moved up and
     * is used only when the screen closes) read "off" every time and wrote "on" every time.
     */
    public static boolean voxyKeepTerrainSet() {
        if (fadeWidth < 0) Tweaks.reload();
        return voxyKeepTerrain;
    }

    public static void setVoxyKeepTerrain(boolean on) {
        if (fadeWidth < 0) Tweaks.reload();
        voxyKeepTerrain = on;
        TweaksSettings.set(VOXY_TERRAIN, Boolean.toString(on));
    }

    /**
     * When the terrain fade pauses with Voxy: while Voxy is drawing ({@link #VOXY_PAUSE_AUTO}), whenever Voxy is
     * installed ({@link #VOXY_PAUSE_ALWAYS}) or never ({@link #VOXY_PAUSE_NEVER}). Counts within half a second.
     */
    public static int voxyPause() {
        if (fadeWidth < 0) Tweaks.reload();
        return voxyPause;
    }

    public static void setVoxyPause(int mode) {
        if (fadeWidth < 0) Tweaks.reload();
        voxyPause = mode == VOXY_PAUSE_ALWAYS || mode == VOXY_PAUSE_NEVER ? mode : VOXY_PAUSE_AUTO;
        TweaksSettings.set(VOXY_PAUSE, VOXY_PAUSE_NAMES[voxyPause]);
    }

    public static boolean sodiumFogOcclusionOff() {
        if (fadeWidth < 0) Tweaks.reload();
        return Tweaks.skyFade() && sodiumFogOcclusionOff;
    }

    /** What is set, whether the sky fade is on or not: for the settings screen (see {@link #voxyKeepTerrainSet}). */
    public static boolean sodiumFogOcclusionOffSet() {
        if (fadeWidth < 0) Tweaks.reload();
        return sodiumFogOcclusionOff;
    }

    public static void setSodiumFogOcclusionOff(boolean on) {
        if (fadeWidth < 0) Tweaks.reload();
        sodiumFogOcclusionOff = on;
        TweaksSettings.set(OCCLUSION, Boolean.toString(on));
    }

    /**
     * Biome fog with Distant Horizons (jars with the hook; off by default): the game's normal fog is put
     * back on the real terrain and handed to Distant Horizons' own fog for the distant terrain.
     */
    public static boolean dhBiomeFog() {
        if (fadeWidth < 0) Tweaks.reload();
        return Tweaks.skyFade() && dhBiomeFog;
    }

    /** What is set, whether the sky fade is on or not: for the settings screen (see {@link #voxyKeepTerrainSet}). */
    public static boolean dhBiomeFogSet() {
        if (fadeWidth < 0) Tweaks.reload();
        return dhBiomeFog;
    }

    public static void setDhBiomeFog(boolean on) {
        if (fadeWidth < 0) Tweaks.reload();
        dhBiomeFog = on;
        TweaksSettings.set(DH_FOG, Boolean.toString(on));
    }

    /** How thick that fog may get on Distant Horizons' terrain, 0 to 1 (1 = far terrain can vanish in it). */
    public static float dhBiomeFogMax() {
        if (fadeWidth < 0) Tweaks.reload();
        return dhBiomeFogMax;
    }

    public static void setDhBiomeFogMax(float max) {
        if (fadeWidth < 0) Tweaks.reload();
        dhBiomeFogMax = Math.max(0f, Math.min(1f, max));
        TweaksSettings.set(DH_FOG_MAX, Float.toString(dhBiomeFogMax));
    }

    /**
     * Clouds behind the fading terrain show through it (jars with the horizon cover: 26.3, 26.2, 26.1.2, 1.21.11 and
     * 1.21.1; and 26.4, where it is the pattern and only counts with Improved Transparency off). Part of the terrain
     * shader, so a change needs a resource reload. True for both ways of doing it.
     */
    public static boolean cloudsThroughFade() {
        return cloudsMode() != CLOUDS_OFF;
    }

    /**
     * How the clouds show through the fade: not at all ({@link #CLOUDS_OFF}), through pixels left out in a pattern
     * ({@link #CLOUDS_PATTERN}), or mixed into the fade from a picture of the clouds ({@link #CLOUDS_SMOOTH}). Smooth
     * is only in jars that draw that picture ({@link io.github.hiveko.presentationtweaks.skyfade.SkyFade#cloudPicture()}); in the others it
     * is stored as it is and works as the pattern.
     */
    public static int cloudsMode() {
        if (fadeWidth < 0) Tweaks.reload();
        return cloudsMode;
    }

    public static void setCloudsMode(int mode) {
        if (fadeWidth < 0) Tweaks.reload();
        cloudsMode = Math.max(CLOUDS_OFF, Math.min(CLOUDS_SMOOTH, mode));
        TweaksSettings.set(CLOUDS, CLOUDS_NAMES[cloudsMode]);
    }

    /** On: the best way this jar has (smooth where it can draw the cloud picture, else the pattern). */
    public static void setCloudsThroughFade(boolean on) {
        setCloudsMode(!on ? CLOUDS_OFF : io.github.hiveko.presentationtweaks.skyfade.SkyFade.cloudPicture() ? CLOUDS_SMOOTH : CLOUDS_PATTERN);
    }

    /**
     * True when that is built into the terrain shader: switched on, in a jar that has the setting's button. Those are
     * the jars with the horizon cover and the 26.4 jar. (26.4 lost the horizon cover's class on 25 December 2026, and
     * with only that asked here its clouds button did nothing until 29 December; Codex's review 103d6076.)
     */
    public static boolean cloudsThroughFadeActive() {
        return (SkyFade.skyExtras() || SkyFade.vanillaFog()) && cloudsThroughFade();
    }

    /** True when the smooth way is built into the terrain shader: chosen, in a jar that draws the cloud picture. */
    public static boolean cloudsSmoothActive() {
        return cloudsThroughFadeActive() && cloudsMode() == CLOUDS_SMOOTH && io.github.hiveko.presentationtweaks.skyfade.SkyFade.cloudPicture();
    }

    /**
     * What a setting gets when the settings file does not name it yet: the value from the separate Sky Fade mod's file,
     * or else its default.
     */
    public static String defaultValue(String key) {
        String old = TweaksSettings.fromOtherFile("sky-fade.properties",
                WIDTH.equals(key) ? "fade_width" : key.substring(PREFIX.length()));
        return old != null && !old.isBlank() ? old.trim() : DEFAULTS.getOrDefault(key, "true");
    }

    /** Takes the settings from the settings file as it was last read. Called by {@link Tweaks#reload}. */
    public static void read() {
        horizonCover = !"false".equalsIgnoreCase(value(COVER));
        thickFogBlend = !"false".equalsIgnoreCase(value(THICK_FOG));
        voxyKeepTerrain = !"false".equalsIgnoreCase(value(VOXY_TERRAIN));
        String pause = value(VOXY_PAUSE);
        voxyPause = "always".equalsIgnoreCase(pause) ? VOXY_PAUSE_ALWAYS
                : "never".equalsIgnoreCase(pause) ? VOXY_PAUSE_NEVER : VOXY_PAUSE_AUTO;
        sodiumFogOcclusionOff = !"false".equalsIgnoreCase(value(OCCLUSION));
        dhBiomeFog = "true".equalsIgnoreCase(value(DH_FOG));
        // "true" (files of Sky Fade up to the first 1.1.0 build) counts as smooth
        String clouds = value(CLOUDS);
        cloudsMode = "false".equalsIgnoreCase(clouds) || "off".equalsIgnoreCase(clouds) ? CLOUDS_OFF
                : "pattern".equalsIgnoreCase(clouds) ? CLOUDS_PATTERN : CLOUDS_SMOOTH;
        dhBiomeFogMax = Math.max(0f, Math.min(1f, number(DH_FOG_MAX)));
        int width = Math.round(number(WIDTH));
        fadeWidth = width <= 0 ? DEFAULT_BLOCKS : Math.min(MAX_BLOCKS, width);
    }

    private static String value(String key) {
        return TweaksSettings.get(key, DEFAULTS.getOrDefault(key, "true")).trim();
    }

    /** A setting that is a number; its default when what the file holds is not one. */
    private static float number(String key) {
        try {
            float v = Float.parseFloat(value(key));
            if (Float.isFinite(v)) return v;
        } catch (NumberFormatException e) {
            // below
        }
        SkyFade.LOGGER.warn("{} in {} is not a number ({}); using {}", key, TweaksSettings.file().getFileName(), value(key), DEFAULTS.get(key));
        return Float.parseFloat(DEFAULTS.get(key));
    }
}
