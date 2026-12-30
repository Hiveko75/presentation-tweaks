package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.systems.RenderSystem;
import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Bloom: light sources as items. In the hand (first and third person), dropped on the ground, in an item frame.
 *
 * <p>Which items: by the item itself, not by its textures, so a resource pack's torch model counts as the game's
 * does. The rule travels with the item's own drawing data, never by the look of its faces: where the game fills
 * the layers of an item stack, each new layer takes the stack's rule ({@link #enter}, {@link #current}); while a
 * layer hands its faces on, the rule is in scope ({@link #submitting}); and each drawing entry made in that scope
 * is noted for this frame ({@link #submitted}). A mod that hands on a changed copy of the faces (More Culling does,
 * for items in frames) changes nothing about that, and an item that only borrows a listed item's model gets no
 * mark.</p>
 *
 * <p>How: the item is drawn as it always is, by the game's shader or a resource pack's. Its faces are then drawn a
 * second time by a draw of this mod that writes only the bloom's mark ({@link BloomItemPipeline},
 * {@code core/bloom_item_mark.fsh}). So it does not matter what shader a pack brings, or whether a face is solid
 * or see-through. Never for the inventory or the hotbar: only while the world or the hand is drawn.</p>
 */
public final class BloomItemGlow {
    private static final Logger LOG = LoggerFactory.getLogger("Presentation Tweaks / Bloom");
    /** Torches: only the brightest texels glow (the flame, not the handle), as on the placed torch. */
    private static final Set<String> TORCH = Set.of("torch", "soul_torch", "redstone_torch", "copper_torch");
    /** Lanterns and the blocks of the glow list that are always lit: the brighter texels glow. */
    private static final Set<String> LIST = Set.of(
            "lantern", "soul_lantern", "copper_lantern", "exposed_copper_lantern", "weathered_copper_lantern",
            "oxidized_copper_lantern", "waxed_copper_lantern", "waxed_exposed_copper_lantern",
            "waxed_weathered_copper_lantern", "waxed_oxidized_copper_lantern",
            "glowstone", "sea_lantern", "shroomlight", "ochre_froglight", "verdant_froglight",
            "pearlescent_froglight", "end_rod");
    /** Half strength, as the placed blocks. */
    private static final Set<String> WEAK = Set.of("magma_block", "jack_o_lantern");
    public static final byte NONE = -1, TORCH_RULE = 0, LIST_RULE = 1, WEAK_RULE = 2;
    /** The variants of the mark draw: rule, then +3 in first person (weaker), then +6 with "only in the dark". */
    public static final int VARIANTS = 12;

    /** Per item: its rule. Items are few and never go away. */
    private static final Map<Item, Byte> ITEM_RULES = new ConcurrentHashMap<>();
    /**
     * The drawing entries of this frame that belong to a listed item, with their rule. Filled and read on the render
     * thread while the world is drawn, and emptied when that ends, so nothing outlives its frame.
     */
    private static final Map<Object, Byte> SUBMITS = new IdentityHashMap<>();
    /** The rule of the layer that is handing its faces on, per thread, like {@link #CURRENT}. */
    private static final ThreadLocal<byte[]> SUBMITTING = ThreadLocal.withInitial(() -> new byte[] {NONE});
    /** The rule of the item whose drawing data is being filled on this thread. */
    private static final ThreadLocal<byte[]> CURRENT = ThreadLocal.withInitial(() -> new byte[] {NONE});
    private static boolean world = false;
    private static volatile boolean failure;
    private static volatile boolean frameFailure;

    private BloomItemGlow() {}

    private static byte rule(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return NONE;
        return ITEM_RULES.computeIfAbsent(stack.getItem(), item -> {
            Identifier name = BuiltInRegistries.ITEM.getKey(item);
            if (!name.getNamespace().equals("minecraft")) return NONE;
            String path = name.getPath();
            return TORCH.contains(path) ? TORCH_RULE : LIST.contains(path) ? LIST_RULE : WEAK.contains(path) ? WEAK_RULE : NONE;
        });
    }

    /** The game starts to fill drawing data from this stack. Returns what to hand to {@link #leave}. */
    public static byte enter(ItemStack stack) {
        byte[] current = CURRENT.get();
        byte before = current[0];
        current[0] = rule(stack);
        return before;
    }

    public static void leave(byte before) { CURRENT.get()[0] = before; }

    /** The rule of the item stack whose layers are being filled on this thread. */
    public static byte current() { return CURRENT.get()[0]; }

    /** A layer starts to hand its faces on: its rule is in scope until {@link #submitted(byte)} puts the old one back. */
    public static byte submitting(byte rule) {
        byte[] scope = SUBMITTING.get();
        byte before = scope[0];
        scope[0] = rule;
        return before;
    }

    public static void submitted(byte before) { SUBMITTING.get()[0] = before; }

    /** A drawing entry for item faces was made. Noted only for a listed item, while the world is drawn. */
    public static void submitted(Object submit) {
        byte rule = SUBMITTING.get()[0];
        if (rule == NONE || !RenderSystem.isOnRenderThread() || !world) return;
        SUBMITS.put(submit, rule);
    }

    /**
     * Set while the game draws the world and the hand. Returns what it was before, which the caller puts back when
     * that draw ends, however it ends.
     */
    public static boolean world(boolean drawing) {
        boolean before = world;
        world = drawing;
        if (!drawing && !SUBMITS.isEmpty()) SUBMITS.clear();
        return before;
    }

    /** Whether the world or the hand is being drawn (and not a menu). */
    public static boolean inWorld() { return world; }

    /** The resources were loaded again (not: a shader source was read): everything is tried again. */
    public static void reloaded() {
        // Release the render thread's scratch slots here so nested item draws can reuse them between reloads.
        CURRENT.remove();
        SUBMITTING.remove();
        failure = false;
        frameFailure = false;
    }

    // Collecting a backing has not touched the shared item buffer. A draw failure still stops both.
    public static boolean frameFailure() { return frameFailure || failure; }

    public static void frameFailed(Throwable error) {
        if (!frameFailure) LOG.error("Glow Item Frame backing bloom disabled until resource reload", error);
        frameFailure = true;
    }

    public static boolean failure() { return failure; }

    public static void failed(RuntimeException error) {
        if (!failure) LOG.error("Bloom item mark draw failed; items do not glow until the resources are loaded again", error);
        failure = true;
    }

    /**
     * The variant of the mark draw for the faces of one item draw, or -1 for no mark: not a listed item, not the
     * world or the hand, the inventory, a frame the bloom does not mark, the switch off, or "only in the dark" on
     * while the item shader in use could not take its value.
     */
    public static int variant(Object submit, List<BakedQuad> faces, ItemDisplayContext context) {
        if (SUBMITS.isEmpty() || !world || failure || faces == null || context == ItemDisplayContext.GUI
                || !BloomPass.marking() || !BloomSettings.items() || faces.isEmpty()) return -1;
        Byte rule = SUBMITS.get(submit);
        if (rule == null) return -1;
        boolean dark = BloomDark.test();
        if (dark && !BloomShaderGate.itemVertex()) return -1;
        return rule + (context.firstPerson() ? 3 : 0) + (dark ? 6 : 0);
    }

    /** The shader defines of a variant: the two limits of the texel rule and the strength. */
    static String[] defines(int variant) {
        int rule = variant % 3;
        boolean firstPerson = (variant / 3) % 2 != 0;
        float gain = (rule == WEAK_RULE ? 0.5f : 1f) * (firstPerson ? 0.5f : 1f);
        return new String[] {rule == TORCH_RULE ? "0.78" : "0.18", rule == TORCH_RULE ? "0.95" : "0.60", Float.toString(gain)};
    }
}
