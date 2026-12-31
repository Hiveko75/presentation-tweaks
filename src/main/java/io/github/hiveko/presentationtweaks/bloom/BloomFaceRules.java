package io.github.hiveko.presentationtweaks.bloom;

import java.util.Set;

/**
 * Bloom: which faces of the chunk meshes glow, and how. The rules and the lists of light textures are the same on
 * every Minecraft version; the hooks in Sodium's mesh building ({@code BloomQuadMixin}) hand in what a version calls
 * its own way. What the bits mean is described there.
 */
public final class BloomFaceRules {
    /** Not one of the eight bits: the place's sky light belongs into bits 3 and 4 of this mark. */
    public static final int WITH_SKY = 0x100;

    private static final Set<String> NATIVE = Set.of(
            "block/torch", "block/soul_torch", "block/redstone_torch", "block/copper_torch",
            "block/lantern", "block/soul_lantern", "block/copper_lantern", "block/exposed_copper_lantern",
            "block/weathered_copper_lantern", "block/oxidized_copper_lantern",
            "block/glowstone", "block/sea_lantern", "block/shroomlight", "block/redstone_lamp_on",
            "block/ochre_froglight_side", "block/ochre_froglight_top",
            "block/verdant_froglight_side", "block/verdant_froglight_top",
            "block/pearlescent_froglight_side", "block/pearlescent_froglight_top",
            "block/end_rod", "block/campfire_fire", "block/soul_campfire_fire",
            // fire and soul fire: every texel of these textures is flame
            "block/fire_0", "block/fire_1", "block/soul_fire_0", "block/soul_fire_1",
            // the bright core of the beacon (its beam is not a block face), and the lit copper bulbs, whole faces
            "block/beacon",
            "block/copper_bulb_lit", "block/copper_bulb_lit_powered",
            "block/exposed_copper_bulb_lit", "block/exposed_copper_bulb_lit_powered",
            "block/weathered_copper_bulb_lit", "block/weathered_copper_bulb_lit_powered",
            "block/oxidized_copper_bulb_lit", "block/oxidized_copper_bulb_lit_powered");
    /**
     * List textures of which only the brightest texels glow, judged on the texture's own colour (the rule torches
     * get): a light set into something that must stay dark. The fire in a lit furnace, blast furnace and smoker, the
     * berries of glow berries, the specks of redstone ore (the block gives light only while it is lit), the embers
     * of campfire logs, the bright parts of a charged respawn anchor. Measured on the game's textures: 3 to 15% of
     * the texels.
     */
    private static final Set<String> STRICT = Set.of(
            "block/furnace_front_on", "block/blast_furnace_front_on", "block/smoker_front_on",
            "block/cave_vines_lit", "block/cave_vines_plant_lit",
            "block/redstone_ore", "block/deepslate_redstone_ore",
            "block/campfire_log_lit", "block/soul_campfire_log_lit",
            "block/respawn_anchor_top", "block/respawn_anchor_side1", "block/respawn_anchor_side2",
            "block/respawn_anchor_side3", "block/respawn_anchor_side4");
    /**
     * List textures that glow at half strength (Hiveko, after the tenth test build: lower). The magma block: its
     * cracks glow, its crust a little. The jack o'lantern: a whole texture, because the rule cannot tell the carved
     * face from the pumpkin's skin.
     */
    private static final Set<String> WEAK = Set.of("block/magma", "block/jack_o_lantern");
    /**
     * List textures judged by their own colour and not by the light on the face, and glowing by their own colour too.
     * Candles and sea pickles come one to four in a block and give more light the more there are, so by the ordinary
     * rule one candle in the dark hardly counted while four glowed fully. Here every one glows alike, in a cave and
     * in daylight. Whole textures: wax and warm top (a candle's flame is a particle), pickle and tip. The dry sea pickle gives no light and is not tagged.
     */
    private static final Set<String> OWN_COLOUR = Set.of(
            "block/sea_pickle",
            // give little light, so the light on their own faces says little: amethyst cluster and buds. Glow lichen
            // was here too and is off the list altogether since 29 December (Hiveko: "switch off glow lichen
            // completely"): judged by its own colour it glowed the same in a pitch-dark cave, also at the weakest step.
            "block/amethyst_cluster", "block/large_amethyst_bud", "block/medium_amethyst_bud",
            "block/small_amethyst_bud",
            "block/candle_lit", "block/white_candle_lit", "block/orange_candle_lit", "block/magenta_candle_lit",
            "block/light_blue_candle_lit", "block/yellow_candle_lit", "block/lime_candle_lit",
            "block/pink_candle_lit", "block/gray_candle_lit", "block/light_gray_candle_lit", "block/cyan_candle_lit",
            "block/purple_candle_lit", "block/blue_candle_lit", "block/brown_candle_lit", "block/green_candle_lit",
            "block/red_candle_lit", "block/black_candle_lit");

    /**
     * List textures at a quarter of the strength, the weakest step there is. Amethyst cluster and buds (Hiveko, after
     * the eleventh test build: "amethyst to glow less", half; after the twelfth: "can the amethysts glow even less?",
     * a quarter). Glow lichen was at this step for one evening (28 December) and is not tagged at all any more.
     */
    private static final Set<String> FAINTER = Set.of(
            "block/amethyst_cluster", "block/large_amethyst_bud", "block/medium_amethyst_bud",
            "block/small_amethyst_bud");
    /**
     * List textures at one and a half times the strength. The hanging lanterns: plain, soul and the four copper ones
     * (Hiveko: "make lanterns glow a bit stonger"). Not the sea lantern. Glow lichen was here until it moved to the
     * weakest step.
     */
    private static final Set<String> STRONGER = Set.of(
            "block/lantern", "block/soul_lantern", "block/copper_lantern", "block/exposed_copper_lantern",
            "block/weathered_copper_lantern", "block/oxidized_copper_lantern");

    /**
     * The strength bits of a list texture. Lit candles, all seventeen, are at a quarter too (Hiveko, 31 December: "only
     * 25%, and the flame on top of it with 100%"; three quarters before). They are the only list textures whose name
     * ends this way. Their flame is a particle, which has no such step and glows fully. 0x18, three quarters, is free.
     */
    static int strength(String path) {
        if (FAINTER.contains(path) || path.endsWith("candle_lit")) return 0x08;
        return STRONGER.contains(path) ? 0x10 : 0;
    }

    private BloomFaceRules() {}

    /** The game's own emissive textures (the models "cross_emissive" and its potted form): firefly bush, open eyeblossom. */
    static boolean gameEmissive(String namespace, String path) {
        return "minecraft".equals(namespace)
                && ("block/firefly_bush_emissive".equals(path) || "block/open_eyeblossom_emissive".equals(path));
    }

    /**
     * The mark of one face, to be added to the material's bits; 0 for none.
     *
     * @param emissive  the face itself asks for full light (a resource pack's glow texture, or the game's own)
     * @param emitting  the block gives light
     * @param torch     it is a lit torch
     * @param magma     it is a magma block
     * @param namespace the texture's namespace, or null if the texture is not known
     */
    public static int mark(boolean emissive, boolean emitting, boolean torch, boolean magma, String namespace, String path) {
        if (emissive) {
            // Even with pack textures off, keep the overlay on a light source and the game's own emissive faces.
            return emitting || BloomSettings.packTextures() || gameEmissive(namespace, path) ? 0x80 | WITH_SKY : 0;
        }
        if (torch) return 0x60;
        if (!emitting || !"minecraft".equals(namespace)) return 0;
        int kind = spriteBits(path);
        return magma && kind == 0x20 ? 0xE0 | WITH_SKY : kind;
    }

    static int spriteBits(String path) {
        if (path.equals("block/lava_still")) return 0xC0;
        int kind = NATIVE.contains(path) ? 0x40 : WEAK.contains(path) ? 0x20
                : STRICT.contains(path) ? 0x60 : OWN_COLOUR.contains(path) ? 0xA0 : 0;
        return kind == 0 ? 0 : kind | strength(path);
    }
}
