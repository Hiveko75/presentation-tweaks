package io.github.hiveko.presentationtweaks.bloom;

import java.util.Set;

/** Bloom: which items are light sources, and how strongly each kind glows. The same on every Minecraft version. */
final class BloomItemRules {
    /** Torches: only the brightest texels glow (the flame, not the handle), as on the placed torch. */
    private static final Set<String> TORCHES = Set.of("torch", "soul_torch", "redstone_torch", "copper_torch");
    /** Lanterns and the blocks of the glow list that are always lit: the brighter texels glow. */
    private static final Set<String> LIGHTS = Set.of(
            "lantern", "soul_lantern", "copper_lantern", "exposed_copper_lantern", "weathered_copper_lantern",
            "oxidized_copper_lantern", "waxed_copper_lantern", "waxed_exposed_copper_lantern",
            "waxed_weathered_copper_lantern", "waxed_oxidized_copper_lantern",
            "glowstone", "sea_lantern", "shroomlight", "ochre_froglight", "verdant_froglight",
            "pearlescent_froglight", "end_rod");
    /** Half strength, as the placed blocks. */
    private static final Set<String> HALF = Set.of("magma_block", "jack_o_lantern");
    static final byte NONE = -1, TORCH = 0, LIST = 1, WEAK = 2;
    /** The variants of the mark draw: rule, then +3 in first person (weaker), then +6 with "only in the dark". */
    static final int VARIANTS = 12;

    private BloomItemRules() {}

    /** The rule of an item, by its name in the game's registry. */
    static byte rule(String namespace, String path) {
        if (!"minecraft".equals(namespace)) return NONE;
        return TORCHES.contains(path) ? TORCH : LIGHTS.contains(path) ? LIST : HALF.contains(path) ? WEAK : NONE;
    }

    static int variant(byte rule, boolean firstPerson, boolean dark) {
        return rule + (firstPerson ? 3 : 0) + (dark ? 6 : 0);
    }

    /** The shader defines of a variant: the two limits of the texel rule and the strength. */
    static String[] defines(int variant) {
        int rule = variant % 3;
        boolean firstPerson = (variant / 3) % 2 != 0;
        float gain = (rule == WEAK ? 0.5f : 1f) * (firstPerson ? 0.5f : 1f);
        return new String[] {rule == TORCH ? "0.78" : "0.18", rule == TORCH ? "0.95" : "0.60", Float.toString(gain)};
    }
}
