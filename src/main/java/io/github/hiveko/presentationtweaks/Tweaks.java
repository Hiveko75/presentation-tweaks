package io.github.hiveko.presentationtweaks;

import java.util.List;
import java.util.Set;

import io.github.hiveko.presentationtweaks.fire.TightFire;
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
 *       beside a thin one ({@link TightFire}).</li>
 * </ul>
 * The last two came over from Convenience Tweaks (20 Dec 2026). A value set there is taken over once, see
 * {@link #defaultValue}.
 */
public final class Tweaks {
    public static final String GLOWING_TRIMS = "glowing_trims";
    public static final String CLEAN_NAME_TAGS = "clean_name_tags";
    public static final String HIDE_OWN_EFFECT_PARTICLES = "hide_own_effect_particles";
    public static final String TIGHT_FIRE = "tight_fire";

    /**
     * The light value of full block light and full sky light (15 and 15, as the game packs them): what the game
     * itself uses for things that ignore the light around them.
     */
    public static final int FULL_BRIGHT = 0xF000F0;

    /** All switches, in the order they are written to the settings file and shown on the settings screen. */
    public static final List<String> KEYS = List.of(GLOWING_TRIMS, CLEAN_NAME_TAGS, HIDE_OWN_EFFECT_PARTICLES,
            TIGHT_FIRE);

    /**
     * Switches whose button names what the tweak takes away ("Name tag background", "Own effect particles"): the
     * button shows OFF while the tweak is on. The settings file always holds the tweak's own state.
     */
    public static final Set<String> SHOWN_INVERTED = Set.of(CLEAN_NAME_TAGS, HIDE_OWN_EFFECT_PARTICLES);

    /** Switches that Convenience Tweaks had before; its settings file is asked once for their value. */
    private static final Set<String> FROM_CONVENIENCE_TWEAKS = Set.of(CLEAN_NAME_TAGS, HIDE_OWN_EFFECT_PARTICLES);

    private static volatile boolean loaded;
    private static volatile boolean glowingTrims;
    private static volatile boolean cleanNameTags;
    private static volatile boolean hideOwnEffectParticles;
    private static volatile boolean tightFire;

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

    /** The current value of a switch, by its key. */
    public static boolean isOn(String key) {
        return switch (key) {
            case GLOWING_TRIMS -> glowingTrims();
            case CLEAN_NAME_TAGS -> cleanNameTags();
            case HIDE_OWN_EFFECT_PARTICLES -> hideOwnEffectParticles();
            case TIGHT_FIRE -> tightFire();
            default -> false;
        };
    }

    /**
     * The value a switch gets when the settings file does not name it yet: on, except that a switch which came over
     * from Convenience Tweaks takes the value that mod's settings file still holds for it. The value is then written
     * to this mod's own file, so the other file is asked only once per switch.
     */
    public static String defaultValue(String key) {
        if (FROM_CONVENIENCE_TWEAKS.contains(key)) {
            String old = TweaksSettings.fromConvenienceTweaks(key);
            if (old != null && "false".equalsIgnoreCase(old.trim())) return "false";
        }
        return "true";
    }

    /**
     * Why a switch has no effect in this game, or null when it works: another mod does the same (its mixins are
     * left out, {@code MixinPlugin}).
     */
    public static Component unavailable(String key) {
        String other = Overlaps.installedName(key);
        return other == null ? null : Component.translatable("presentation-tweaks.unavailable.other_mod", other);
    }

    /**
     * Sets a switch, writes it to the settings file and uses it at once. For no floating fire that means changing
     * the fire block and drawing the world again.
     */
    public static void set(String key, boolean on) {
        TweaksSettings.set(key, Boolean.toString(on));
        reload();
        if (TIGHT_FIRE.equals(key)) TightFire.apply(true);
    }

    /** Reads the switches from the settings file again. */
    public static synchronized void reload() {
        TweaksSettings.writeMissing(KEYS);
        glowingTrims = read(GLOWING_TRIMS);
        cleanNameTags = read(CLEAN_NAME_TAGS);
        hideOwnEffectParticles = read(HIDE_OWN_EFFECT_PARTICLES);
        tightFire = read(TIGHT_FIRE);
        loaded = true;
    }

    private static boolean read(String key) {
        return !"false".equalsIgnoreCase(TweaksSettings.get(key, "true").trim());
    }
}
