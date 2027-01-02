package io.github.hiveko.presentationtweaks;

import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import io.github.hiveko.presentationtweaks.fire.TightFire;
import io.github.hiveko.presentationtweaks.bloom.BloomSettings;
import io.github.hiveko.presentationtweaks.halo.SkyHalo;
import io.github.hiveko.presentationtweaks.light.ExplosionLightSettings;
import io.github.hiveko.presentationtweaks.fxaa.Fxaa;
import io.github.hiveko.presentationtweaks.fxaa.FxaaCompat;
import io.github.hiveko.presentationtweaks.skyfade.SkyFade;
import io.github.hiveko.presentationtweaks.skyfade.SodiumCheck;
import io.github.hiveko.presentationtweaks.skyfade.config.SkyFadeConfig;
import net.minecraft.network.chat.Component;

/**
 * Presentation Tweaks: changes to how the game looks, each with its own switch in
 * config/presentation-tweaks.properties (all on by default; the file is written with every switch the first time
 * the game starts). The sister mod Convenience Tweaks holds the tweaks that change how the game is used.
 * <ul>
 *   <li>{@code glowing_trims}: armor trims are drawn with the full light value, so they stay bright in the dark
 *       ({@code mixin.trims});</li>
 *   <li>{@code clean_name_tags}: name tags are drawn without their dark background ({@code mixin.nametags});</li>
 *   <li>{@code hide_own_effect_particles}: your own potion effect particles are not drawn in first person
 *       ({@code mixin.particles});</li>
 *   <li>{@code tight_fire}: fire is drawn against the block it burns on instead of floating above a low block or
 *       beside a thin one ({@link TightFire});</li>
 *   <li>{@code sky_fade}: the terrain at the edge of the render distance fades into the sky behind it
 *       ({@link SkyFade}; its own settings are in {@link SkyFadeConfig});</li>
 *   <li>{@code fxaa}: anti-aliasing of the finished world picture, off, medium or high ({@link Fxaa}; high
 *       at first). The one setting that is not a plain switch;</li>
 *   <li>{@code sun_moon_halo}: a wide, soft light around the sun and a fainter one around the moon ({@link SkyHalo}).</li>
 * </ul>
 * {@code clean_name_tags} and {@code hide_own_effect_particles} came over from Convenience Tweaks (20 Dec 2026). A value set there is taken over once, see
 * {@link #defaultValue}. {@code sky_fade} was the separate mod Sky Fade; the values in its settings file are taken over
 * the same way.
 */
public final class Tweaks {
    public static final String GLOWING_TRIMS = "glowing_trims";
    public static final String CLEAN_NAME_TAGS = "clean_name_tags";
    public static final String HIDE_OWN_EFFECT_PARTICLES = "hide_own_effect_particles";
    public static final String TIGHT_FIRE = "tight_fire";
    public static final String SKY_FADE = "sky_fade";
    /** Anti-aliasing: one of {@link Fxaa#VALUES}, not true or false. */
    public static final String FXAA = "fxaa";

    /**
     * The light value of full block light and full sky light (15 and 15, as the game packs them): what the game
     * itself uses for things that ignore the light around them.
     */
    public static final int FULL_BRIGHT = 0xF000F0;

    /** All switches, in the order they are written to the settings file. The screen has its own groups ({@code TweaksScreen}). */
    public static final List<String> KEYS = List.of(GLOWING_TRIMS, CLEAN_NAME_TAGS, HIDE_OWN_EFFECT_PARTICLES,
            TIGHT_FIRE, SKY_FADE, FXAA, BloomSettings.KEY, BloomSettings.FAR_KEY, BloomSettings.SKY_KEY,
            BloomSettings.DARK_KEY, BloomSettings.ITEMS_KEY, BloomSettings.PARTICLES_KEY, BloomSettings.CREATURES_KEY,
            BloomSettings.PACK_KEY, ExplosionLightSettings.KEY, SkyHalo.KEY);

    private static final Set<String> BLOOM_KEYS = Set.of(BloomSettings.KEY, BloomSettings.FAR_KEY,
            BloomSettings.SKY_KEY, BloomSettings.DARK_KEY, BloomSettings.ITEMS_KEY,
            BloomSettings.PARTICLES_KEY, BloomSettings.CREATURES_KEY, BloomSettings.PACK_KEY);

    /** Everything the settings file holds, in the order it is written: the switches, then the sky fade's settings. */
    public static final List<String> FILE_KEYS = Stream.concat(KEYS.stream(), SkyFadeConfig.KEYS.stream()).toList();

    /**
     * Switches whose button names what the tweak takes away ("Name tag background", "Own effect particles"): the
     * button shows OFF while the tweak is on. The settings file always holds the tweak's own state.
     */
    public static final Set<String> SHOWN_INVERTED = Set.of(CLEAN_NAME_TAGS, HIDE_OWN_EFFECT_PARTICLES);

    /** Switches that Convenience Tweaks had before; its settings file is asked once for their value. */
    private static final Set<String> FROM_CONVENIENCE_TWEAKS = Set.of(CLEAN_NAME_TAGS, HIDE_OWN_EFFECT_PARTICLES);

    private static volatile boolean loaded = false;
    private static volatile boolean glowingTrims = false;
    private static volatile boolean cleanNameTags = false;
    private static volatile boolean hideOwnEffectParticles = false;
    private static volatile boolean tightFire = false;
    private static volatile boolean skyFade = false;
    private static volatile int fxaaLevel = 0;

    private Tweaks() {}

    /** Whether armor trims are drawn at full brightness. Asked for every trim that is drawn. */
    public static boolean glowingTrims() {
        if (!loaded) reload();
        return glowingTrims;
    }

    /** Whether name tags are drawn without their background. Asked for every name tag that is drawn. */
    public static boolean cleanNameTags() {
        if (!loaded) reload();
        return cleanNameTags;
    }

    /** Whether your own effect particles are left out in first person. Asked when the game spawns one. */
    public static boolean hideOwnEffectParticles() {
        if (!loaded) reload();
        return hideOwnEffectParticles;
    }

    /**
     * Whether fire is drawn against the block it burns on. Read by {@link TightFire#apply} only, when the game
     * starts and when the switch changes: nothing asks for it while the world is drawn.
     */
    public static boolean tightFire() {
        if (!loaded) reload();
        return tightFire;
    }

    /** Whether the sky fade is on. Asked a few times per frame. */
    public static boolean skyFade() {
        if (!loaded) reload();
        return skyFade;
    }

    /** The anti-aliasing level, 0 (off) to 2 (high): the index in {@link Fxaa#VALUES}. Asked once per frame. */
    public static int fxaaLevel() {
        if (!loaded) reload();
        return fxaaLevel;
    }

    /** The current value of a switch, by its key. */
    public static boolean isOn(String key) {
        return switch (key) {
            case GLOWING_TRIMS -> glowingTrims();
            case CLEAN_NAME_TAGS -> cleanNameTags();
            case HIDE_OWN_EFFECT_PARTICLES -> hideOwnEffectParticles();
            case TIGHT_FIRE -> tightFire();
            case SKY_FADE -> skyFade();
            case FXAA -> fxaaLevel() != Fxaa.OFF;
            case ExplosionLightSettings.KEY -> ExplosionLightSettings.on();
            case SkyHalo.KEY -> SkyHalo.on();
            default -> bloomSwitch(key);
        };
    }

    private static boolean bloomSwitch(String key) {
        return switch (key) {
            case BloomSettings.FAR_KEY -> BloomSettings.distantLights();
            case BloomSettings.SKY_KEY -> BloomSettings.sunAndMoon();
            case BloomSettings.DARK_KEY -> BloomSettings.onlyInTheDark();
            case BloomSettings.ITEMS_KEY -> BloomSettings.items();
            case BloomSettings.PARTICLES_KEY -> BloomSettings.particles();
            case BloomSettings.CREATURES_KEY -> BloomSettings.creatures();
            case BloomSettings.PACK_KEY -> BloomSettings.packTextures();
            default -> false;
        };
    }

    /**
     * The value a switch gets when the settings file does not name it yet: on, except that a switch which came over
     * from Convenience Tweaks takes the value that mod's settings file still holds for it. The value is then written
     * to this mod's own file, so the other file is asked only once per switch.
     */
    public static String defaultValue(String key) {
        if (BloomSettings.KEY.equals(key)) return BloomSettings.DEFAULT;
        if (FXAA.equals(key)) return Fxaa.VALUES.get(Fxaa.HIGH);
        if (SkyFadeConfig.KEYS.contains(key)) return SkyFadeConfig.defaultValue(key);
        if (FROM_CONVENIENCE_TWEAKS.contains(key)) {
            String old = TweaksSettings.fromOtherFile("convenience-tweaks.properties", key);
            if (old != null && "false".equalsIgnoreCase(old.trim())) return "false";
        }
        return "true";
    }

    /**
     * Why a switch has no effect in this game, or null when it works: another mod does the same (its mixins are
     * left out, {@code MixinPlugin}), or the mod it works with is missing (the sky fade needs Sodium).
     */
    public static Component unavailable(String key) {
        String other = Overlaps.installedName(key);
        if (other != null) return Component.translatable("presentation-tweaks.unavailable.other_mod", other);
        if (key != null && BLOOM_KEYS.contains(key)
                && (!BloomSettings.available() || Overlaps.installed(Overlaps.FXAA) != null)) {
            return Component.translatable("presentation-tweaks.option.bloom_strength.unavailable");
        }
        if (SkyHalo.KEY.equals(key) && Overlaps.installed(Overlaps.FXAA) != null) {
            return Component.translatable("presentation-tweaks.unavailable.not_with", Overlaps.installedName(Overlaps.FXAA));
        }
        if (ExplosionLightSettings.KEY.equals(key) && !ExplosionLightSettings.available()) {
            return Component.translatable("presentation-tweaks.unavailable.needs_mod", ExplosionLightSettings.MOD_NAME);
        }
        if (SKY_FADE.equals(key) && !SodiumCheck.sodium()) {
            return Component.translatable("presentation-tweaks.unavailable.needs_mod", "Sodium");
        }
        return null;
    }

    /**
     * Sets the switch {@code sky_fade} without loading the resources again: the settings screen does that once when
     * it closes, together with a changed fade width ({@code HorizonFadeRows}).
     */
    public static void setSkyFadeOnly(boolean on) {
        TweaksSettings.set(SKY_FADE, Boolean.toString(on));
        reload();
        SkyFade.invalidatePause();
    }

    /** Steps the anti-aliasing setting to its next value (off, medium, high, off), writes and uses it. */
    public static void cycleFxaa() {
        int next = (fxaaLevel() + 1) % Fxaa.VALUES.size();
        TweaksSettings.set(FXAA, Fxaa.VALUES.get(next));
        reload();
        FxaaCompat.retry();
    }

    /**
     * Sets a switch, writes it to the settings file and uses it at once. For no floating fire that means changing
     * the fire block and drawing the world again; for the sky fade on 26.4, loading the resources again.
     */
    public static void set(String key, boolean on) {
        TweaksSettings.set(key, Boolean.toString(on));
        reload();
        if (TIGHT_FIRE.equals(key)) TightFire.apply(true);
        if (SKY_FADE.equals(key)) SkyFade.switched();
        // the halo takes the place of the sun's and the moon's bloom, so switching it off brings that back
        if (BloomSettings.SKY_KEY.equals(key) && on || SkyHalo.KEY.equals(key) && !on) BloomSettings.skyEnabled();
        // which faces are marked is decided while the chunk meshes are built: draw the world again
        if (BloomSettings.PACK_KEY.equals(key) && BloomSettings.available() && BloomSettings.percent() > 0) {
            var mc = net.minecraft.client.Minecraft.getInstance();
            if (mc.level != null) io.github.hiveko.presentationtweaks.fire.FireCompat.redrawWorld(mc);
        }
    }

    /** Reads the switches from the settings file again. */
    public static synchronized void reload() {
        TweaksSettings.writeMissing(FILE_KEYS);
        glowingTrims = read(GLOWING_TRIMS);
        cleanNameTags = read(CLEAN_NAME_TAGS);
        hideOwnEffectParticles = read(HIDE_OWN_EFFECT_PARTICLES);
        tightFire = read(TIGHT_FIRE);
        skyFade = read(SKY_FADE);
        SkyFadeConfig.read();
        fxaaLevel = readFxaa();
        BloomSettings.reload();
        ExplosionLightSettings.reload();
        SkyHalo.reload();
        loaded = true;
    }

    /**
     * {@code fxaa}: off, medium or high; a hand-written true counts as high, false or anything else as off. "low",
     * a level up to 21 Dec 2026, now counts as medium.
     */
    private static int readFxaa() {
        String v = TweaksSettings.get(FXAA, Fxaa.VALUES.get(Fxaa.HIGH)).trim().toLowerCase(java.util.Locale.ROOT);
        if (v.equals("true")) return Fxaa.HIGH;
        if (v.equals("low")) return Fxaa.MEDIUM;
        int level = Fxaa.VALUES.indexOf(v);
        return level < 0 ? Fxaa.OFF : level;
    }

    private static boolean read(String key) {
        return !"false".equalsIgnoreCase(TweaksSettings.get(key, "true").trim());
    }
}
