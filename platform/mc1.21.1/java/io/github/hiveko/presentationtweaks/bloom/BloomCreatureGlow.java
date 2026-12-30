package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import io.github.hiveko.presentationtweaks.mixin.bloom.BloomTypeNameAccessor;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Bloom: the glowing parts of mobs on Minecraft 1.21.1. Which parts, as on the newer versions: the game's own glowing
 * layers ({@code eyes}: spider, cave spider, enderman, phantom, the dragon; {@code entity_translucent_emissive}: the
 * warden's and the breeze's), and for any other mob model the texture Entity Texture Features names as emissive
 * ({@link EtfMobs}).
 *
 * <p>How: the model is drawn as it always is. Then the same model is drawn once more, into a buffer of this mod
 * ({@link BloomCreatureMarkMesh}) with a pose stack of this mod, and handed on to a draw that writes only the
 * bloom's mark where the glow texture is bright ({@link MarkQueue}, {@code core/bloom_creature_mark.fsh}).</p>
 *
 * <p>This version draws a mob directly and keeps no record of what is drawn with what, so three things are noted on the
 * way: the mob being drawn and its light ({@link #drawing}), and the draw type its renderer last asked a buffer
 * for ({@link #asked}). Render thread only.</p>
 */
public final class BloomCreatureGlow {
    /** The same drawing once more, into another buffer and with another pose stack. */
    public interface Drawing {
        void draw(PoseStack pose, VertexConsumer buffer, int light);
    }

    private record Key(ResourceLocation texture, boolean dark, boolean cull, boolean cutout) {}

    private static final Logger LOG = LoggerFactory.getLogger("Presentation Tweaks / Bloom");
    private static final Map<Key, MarkType> TYPES = new HashMap<>();
    /** For the second drawing of a model: never the game's own pose stack. */
    private static final PoseStack MARK_POSE = new PoseStack();
    private static boolean failure = false;
    /** Sodium's bulk writer is not there for the mark's buffers: no mob glows, and that is said once. */
    private static boolean noWriter = false;
    private static Entity entity = null;
    private static int light = 0;
    private static RenderType asked = null;

    private BloomCreatureGlow() {}

    /** Whether mob models get a mark draw in the frame being drawn. */
    private static boolean on() {
        return !failure && !noWriter && BloomSettings.creatures() && BloomPass.marking() && BloomItemGlow.inWorld();
    }

    public static boolean failure() { return failure; }

    public static void failed(RuntimeException error) {
        if (!failure) LOG.error("Bloom creature mark draw failed; creatures do not glow until the resources are loaded again", error);
        failure = true;
    }

    /** The resources were loaded again: everything is tried again, with new draw types for the textures. */
    public static void reloaded() {
        failure = false;
        EtfMobs.reloaded();
        BloomCreatureMarkMesh.abandon();
        TYPES.clear();
    }

    /** The renderer is closed: the buffer the models are recorded into is given back. */
    public static void released() { BloomCreatureMarkMesh.abandon(); }

    /** The mob being drawn, for the caller to put back when a mob is drawn from inside another's drawing. */
    public static Entity entity() { return entity; }

    public static int light() { return light; }

    /** The game draws this mob now, with this packed light; null when it is done. */
    public static void drawing(Entity mob, int packedLight) {
        entity = mob;
        light = packedLight;
        asked = null;
    }

    /** A mob's renderer asks for the buffer of this draw type. */
    public static RenderType asked(RenderType type) {
        asked = type;
        return type;
    }

    /**
     * The game has just put a model into the buffer it asked for last. {@code colour} is the one the model was handed
     * on with: its alpha is how strongly a fading layer is drawn right now.
     */
    public static void mark(PoseStack pose, int colour, Drawing again) {
        if (!on() || asked == null || (colour >>> 24) == 0) return;
        try {
            MarkType type = markType(asked);
            if (type == null || !record(pose.last(), again)) return;
            try {
                if (!BloomCreatureMarkMesh.copyTo(MarkQueue.buffer(type))) noWriter();
            } finally {
                // the recorded model is let go of also when the copy failed
                BloomCreatureMarkMesh.discard();
            }
        } catch (RuntimeException error) {
            failed(error);
        }
    }

    /** The mark draw for a model drawn with this draw type, or null for no mark. */
    private static MarkType markType(RenderType drawn) {
        if (drawn.isOutline() || !(drawn instanceof BloomTypeInfo info)) return null;
        String name = ((BloomTypeNameAccessor) drawn).presentationTweaks$name();
        boolean eyes = "eyes".equals(name);
        boolean layer = eyes || "entity_translucent_emissive".equals(name);
        if (!layer && !(BloomSettings.packTextures() && entity != null && name != null
                && (name.startsWith("entity_") || name.startsWith("armor_")))) return null;
        ResourceLocation texture = info.presentationTweaks$texture();
        if (texture == null) return null;
        // While one of Entity Texture Features' per-mob layer overrides is in force it hands out another draw type
        // than the one asked for. No mark for such a mob, and none where that cannot be told.
        if (EtfMobs.redirectedLayer(entity, ResourceLocation.class)) return null;
        // A layer of the game: the mark follows that layer's own draw (which faces it leaves out, below which texture
        // alpha it draws nothing). A pack's texture: the other mod's usual draw, both sides and a limit of 0.1.
        if (layer) return type(new Key(texture, BloomDark.test(), info.presentationTweaks$culls(), !eyes));
        ResourceLocation glow = (ResourceLocation) EtfMobs.emissive(entity, entity, texture, ResourceLocation.class);
        return glow == null ? null : type(new Key(glow, BloomDark.test(), false, true));
    }

    private static MarkType type(Key key) {
        return TYPES.computeIfAbsent(key, made -> {
            String name = "bloom_creature_mark" + (key.dark() ? "_dark" : "") + (key.cutout() ? "_cutout" : "");
            List<String> defines = new ArrayList<>(List.of("PT_BLOOM_CREATURE"));
            if (key.dark()) defines.add("PT_BLOOM_DARK");
            if (key.cutout()) defines.add("PT_SOURCE_CUTOUT 0.1");
            String[] list = defines.toArray(String[]::new);
            return new MarkType("pt_" + name, key.cull() ? RenderType.entityCutout(key.texture())
                    : RenderType.entityCutoutNoCull(key.texture()), () -> BloomShaders.mark(name, "bloom_creature_mark", list), true);
        });
    }

    /**
     * Draws the model once more, into this mod's own buffer. True if it came through and its mesh is whole quads.
     * The light is the mob's sky light and no block light: the glowing layers themselves are drawn at full light, which
     * would read as daylight everywhere for "only in the dark".
     */
    private static boolean record(PoseStack.Pose pose, Drawing again) {
        VertexConsumer mesh = BloomCreatureMarkMesh.begin();
        if (mesh == null) {
            if (!BloomCreatureMarkMesh.supported()) noWriter();
            return false;
        }
        try {
            // a model that failed last time may have left poses on the stack
            while (!MARK_POSE.clear()) MARK_POSE.popPose();
            MARK_POSE.last().pose().set(pose.pose());
            MARK_POSE.last().normal().set(pose.normal());
            again.draw(MARK_POSE, mesh, PlaceLight.skyOnly(light));
            return BloomCreatureMarkMesh.finish();
        } catch (RuntimeException error) {
            BloomCreatureMarkMesh.abandon();
            failed(error);
            return false;
        }
    }

    private static void noWriter() {
        if (!noWriter) LOG.warn("Sodium's bulk vertex writer is not there for the mob mark draw; mobs do not glow");
        noWriter = true;
    }
}
