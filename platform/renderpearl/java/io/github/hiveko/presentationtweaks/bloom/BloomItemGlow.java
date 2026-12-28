package io.github.hiveko.presentationtweaks.bloom;

import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemDisplayContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Bloom: light sources as items. In the hand (first and third person), dropped on the ground, in an item frame: the
 * game draws every item of the world through one place, and each face names its texture. A face whose texture is on
 * the lists below is sent to a copy of the game's cut-out item draw type whose shader writes the bloom's mark
 * ({@link BloomItemPipeline}). Never for the inventory or the hotbar: only while the world or the hand is drawn.
 */
public final class BloomItemGlow {
    private static final Logger LOG = LoggerFactory.getLogger("Presentation Tweaks / Bloom");
    /** Torches as items use the block's texture; only the brightest texels glow, as on the placed torch. */
    private static final Set<String> TORCH = Set.of(
            "block/torch", "block/soul_torch", "block/redstone_torch", "block/copper_torch");
    /** The lanterns' item textures, and blocks of the glow list that look the same in the hand. */
    private static final Set<String> LIST = Set.of(
            "item/lantern", "item/soul_lantern", "item/copper_lantern", "item/exposed_copper_lantern",
            "item/weathered_copper_lantern", "item/oxidized_copper_lantern",
            "block/glowstone", "block/sea_lantern", "block/shroomlight",
            "block/ochre_froglight_side", "block/ochre_froglight_top",
            "block/verdant_froglight_side", "block/verdant_froglight_top",
            "block/pearlescent_froglight_side", "block/pearlescent_froglight_top", "block/end_rod");
    /** Half strength, as the placed blocks. */
    private static final Set<String> WEAK = Set.of("block/magma", "block/jack_o_lantern");
    public static final int TORCH_RULE = 0, LIST_RULE = 1, WEAK_RULE = 2;
    /** The variants of the draw type: rule, then +3 in first person (weaker), then +6 with "only in the dark". */
    public static final int VARIANTS = 12;

    /** Per texture: the rule, or -1. Render thread only; a texture that is gone takes its entry with it. */
    private static final Map<TextureAtlasSprite, Byte> RULES = new WeakHashMap<>();
    private static boolean world;
    private static boolean failure;
    /** Whether the code was added to both stages of the game's item shader when it was last loaded. */
    private static volatile boolean vertexPatched, fragmentPatched;

    private BloomItemGlow() {}

    /**
     * Set while the game draws the world and the hand. Returns what it was before, which the caller puts back when
     * that draw ends, however it ends.
     */
    public static boolean world(boolean drawing) {
        boolean before = world;
        world = drawing;
        return before;
    }

    /** The resources were loaded again (not: a shader source was read): a draw type that failed is tried again. */
    public static void reloaded() { failure = false; }

    /** A stage of the item shader was read: whether the bloom's code could be added to it. */
    public static void patched(boolean vertex, boolean applied) {
        if (vertex) vertexPatched = applied; else fragmentPatched = applied;
    }

    public static void failed(RuntimeException error) {
        if (!failure) LOG.error("Bloom item pipeline failed; items are drawn by the game's own", error);
        failure = true;
    }

    private static Byte rule(TextureAtlasSprite sprite) {
        Identifier name = sprite.contents().name();
        if (!name.getNamespace().equals("minecraft")) return -1;
        String path = name.getPath();
        return (byte) (TORCH.contains(path) ? TORCH_RULE : LIST.contains(path) ? LIST_RULE : WEAK.contains(path) ? WEAK_RULE : -1);
    }

    /** The draw type for one face of an item: the marking copy for a listed texture, otherwise the one given. */
    public static RenderType select(RenderType base, TextureAtlasSprite sprite, ItemDisplayContext context) {
        if (!world || failure || !vertexPatched || !fragmentPatched || base == null || sprite == null
                || context == ItemDisplayContext.GUI || !BloomPass.marking() || !BloomSettings.items()) return base;
        byte rule = RULES.computeIfAbsent(sprite, BloomItemGlow::rule);
        if (rule < 0) return base;
        try {
            int variant = rule + (context.firstPerson() ? 3 : 0) + (BloomSettings.onlyInTheDark() ? 6 : 0);
            RenderType glow = BloomItemPipeline.type(base, variant);
            return glow != null ? glow : base;
        } catch (RuntimeException error) {
            failed(error);
            return base;
        }
    }

    /** The shader defines of a variant: the two limits of the texel rule and the strength. */
    static String[] defines(int variant) {
        int rule = variant % 3;
        boolean firstPerson = (variant / 3) % 2 == 1;
        float gain = (rule == WEAK_RULE ? 0.5f : 1f) * (firstPerson ? 0.5f : 1f);
        return new String[] {rule == TORCH_RULE ? "0.78" : "0.18", rule == TORCH_RULE ? "0.95" : "0.60", Float.toString(gain)};
    }
}
