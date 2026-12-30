package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Bloom: light sources as items on Minecraft 1.21.1. In the hand (first and third person), dropped on the ground, in
 * an item frame. Which items: {@link BloomItemRules}, by the item itself, so a resource pack's torch model counts as
 * the game's does.
 *
 * <p>The item is drawn as it always is. Its faces are then put a second time, placed the same way, into a draw of
 * this mod that writes only the bloom's mark ({@link MarkType}, {@code core/bloom_item_mark.fsh}), so it does not
 * matter how the item itself is drawn. Never for the inventory or the hotbar: only while the world or the hand is
 * drawn. Render thread only.</p>
 */
public final class BloomItemGlow {
    private static final Logger LOG = LoggerFactory.getLogger("Presentation Tweaks / Bloom");
    private static final Direction[] FACES = Direction.values();
    /** Per item: its rule. Items are few and never go away. */
    private static final Map<Item, Byte> RULES = new IdentityHashMap<>();
    private static final MarkType[] TYPES = new MarkType[BloomItemRules.VARIANTS];
    private static final Map<Boolean, MarkType> FRAMES = new HashMap<>();
    private static boolean world = false;
    private static boolean failure = false;
    private static boolean frameFailure = false;

    private BloomItemGlow() {}

    /** The game draws an item, or has just drawn it. {@code pose} is as it was handed to the game's method. */
    public static void mark(ItemStack stack, ItemDisplayContext context, boolean leftHand, PoseStack pose, int light,
                            int overlay, BakedModel model) {
        if (!world || failure || context == ItemDisplayContext.GUI || stack.isEmpty() || !BloomPass.marking()
                || !BloomSettings.items()) return;
        byte rule = RULES.computeIfAbsent(stack.getItem(), item -> {
            ResourceLocation name = BuiltInRegistries.ITEM.getKey(item);
            return BloomItemRules.rule(name.getNamespace(), name.getPath());
        });
        if (rule == BloomItemRules.NONE || model.isCustomRenderer()) return;
        MarkType type = type(BloomItemRules.variant(rule, context.firstPerson(), BloomDark.test()));
        int sky = PlaceLight.skyOnly(light);
        pose.pushPose();
        try {
            // the game's own steps, so the faces land on the same pixels
            model.getTransforms().getTransform(context).apply(leftHand, pose);
            pose.translate(-0.5F, -0.5F, -0.5F);
            VertexConsumer marks = MarkQueue.buffer(type);
            RandomSource random = RandomSource.create();
            for (int i = 0; i <= FACES.length; i++) {
                random.setSeed(42L);
                // the mark reads the texture's own colour, so a tint does not matter
                for (BakedQuad quad : model.getQuads(null, i < FACES.length ? FACES[i] : null, random))
                    marks.putBulkData(pose.last(), quad, 1f, 1f, 1f, 1f, sky, overlay);
            }
        } catch (RuntimeException error) {
            MarkQueue.clear();
            failed(error);
        } finally {
            pose.popPose();
        }
    }

    private static MarkType type(int variant) {
        MarkType type = TYPES[variant];
        if (type == null) {
            String[] values = BloomItemRules.defines(variant);
            String[] defines = new String[variant >= 6 ? 5 : 4];
            defines[0] = "PT_BLOOM_ITEM";
            defines[1] = "PT_BLOOM_ITEM_LOW " + values[0];
            defines[2] = "PT_BLOOM_ITEM_HIGH " + values[1];
            defines[3] = "PT_BLOOM_ITEM_GAIN " + values[2];
            if (variant >= 6) defines[4] = "PT_BLOOM_DARK";
            type = blocks("bloom_item_mark_" + variant, defines);
            TYPES[variant] = type;
        }
        return type;
    }

    /** The mark of a Glow Item Frame's backing. */
    static MarkType frame(boolean dark) {
        return FRAMES.computeIfAbsent(dark, made -> dark
                ? blocks("bloom_frame_mark_dark", "PT_BLOOM_FRAME", "PT_BLOOM_ITEM_GAIN 0.5", "PT_BLOOM_DARK")
                : blocks("bloom_frame_mark", "PT_BLOOM_FRAME", "PT_BLOOM_ITEM_GAIN 0.5"));
    }

    /** Whether this is the mark of a frame's backing and not of an item. */
    static boolean isFrame(MarkType type) { return FRAMES.containsValue(type); }

    private static MarkType blocks(String name, String... defines) {
        return new MarkType("pt_" + name, RenderType.entityCutout(TextureAtlas.LOCATION_BLOCKS),
                () -> BloomShaders.mark(name, "bloom_item_mark", defines), false);
    }

    /**
     * Set while the game draws the world and the hand. Returns what it was before, which the caller puts back when
     * that draw ends, however it ends.
     */
    public static boolean world(boolean drawing) {
        boolean before = world;
        world = drawing;
        if (!drawing) MarkQueue.clear();
        return before;
    }

    /** Whether the world or the hand is being drawn (and not a menu). */
    public static boolean inWorld() { return world; }

    public static void reloaded() {
        failure = false;
        frameFailure = false;
    }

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
}
