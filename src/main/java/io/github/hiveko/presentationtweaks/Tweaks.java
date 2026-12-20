package io.github.hiveko.presentationtweaks;

import java.util.List;

import net.minecraft.network.chat.Component;

/**
 * Presentation Tweaks: changes to how the game looks, each with its own switch in
 * config/presentation-tweaks.properties (all on by default; the file is written with every switch the first time
 * the game starts). The sister mod Convenience Tweaks holds the tweaks that change how the game is used.
 * <ul>
 *   <li>{@code glowing_trims}: armor trims are drawn with the full light value, so they stay bright in the dark
 *       ({@code mixin.trims}).</li>
 * </ul>
 */
public final class Tweaks {
    public static final String GLOWING_TRIMS = "glowing_trims";

    /**
     * The light value of full block light and full sky light (15 and 15, as the game packs them): what the game
     * itself uses for things that ignore the light around them.
     */
    public static final int FULL_BRIGHT = 0xF000F0;

    /** All switches, in the order they are written to the settings file. */
    public static final List<String> KEYS = List.of(GLOWING_TRIMS);

    private static volatile boolean loaded;
    private static volatile boolean glowingTrims;

    private Tweaks() {}

    /** Whether armor trims are drawn at full brightness. Asked for every trim that is drawn. */
    public static boolean glowingTrims() {
        if (!loaded) reload();
        return glowingTrims;
    }

    /** The current value of a switch, by its key. */
    public static boolean isOn(String key) {
        return GLOWING_TRIMS.equals(key) && glowingTrims();
    }

    /** The value a switch has when the settings file does not name it. */
    public static String defaultValue(String key) {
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

    /** Sets a switch, writes it to the settings file and uses it at once. */
    public static void set(String key, boolean on) {
        TweaksSettings.set(key, Boolean.toString(on));
        reload();
    }

    /** Reads the switches from the settings file again. */
    public static synchronized void reload() {
        TweaksSettings.writeMissing(KEYS);
        glowingTrims = read(GLOWING_TRIMS);
        loaded = true;
    }

    private static boolean read(String key) {
        return !"false".equalsIgnoreCase(TweaksSettings.get(key, "true").trim());
    }
}
