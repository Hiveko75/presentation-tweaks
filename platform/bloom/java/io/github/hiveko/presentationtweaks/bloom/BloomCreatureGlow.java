package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import io.github.hiveko.presentationtweaks.mixin.bloom.BloomSetupAccessor;
import io.github.hiveko.presentationtweaks.mixin.bloom.BloomTextureBindingAccessor;
import io.github.hiveko.presentationtweaks.mixin.bloom.BloomTypeInfoAccessor;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Bloom: the glowing parts of creatures (Hiveko, 29 December: "some emissive textures on entities would be nice,
 * like spider eyes, or the ones added by fresh animations emissive").
 *
 * <p>Which parts. The game's own: a model handed on with the draw type {@code eyes} (spider, cave spider, enderman,
 * phantom) or {@code entity_translucent_emissive}; the texture of that draw type is the glow texture. A resource
 * pack's: for any other creature model, Entity Texture Features is asked through its public interface
 * ({@code ETFApi.getCurrentETFEmissiveTextureOfEntityOrNull}) whether that creature has an emissive texture for the
 * model's texture right now. That question finds a glow texture also where the other mod does not draw it, so its
 * own rule is asked first, through the same interface: its emissive switch, and its per-creature list for the
 * creature's key ({@code EtfMobs}). Nothing inside that mod is hooked, and it is looked up by name, so
 * this mod is built without it.</p>
 *
 * <p>How: as for items ({@link BloomItemGlow}). The model is drawn as it always is; then the same model is drawn
 * once more, into a draw that writes only the bloom's mark where the glow texture is bright
 * ({@code BloomCreaturePipeline}, {@code core/bloom_creature_mark.fsh}). It goes into a buffer of this mod first
 * ({@code BloomCreatureMarkMesh}, a buffer of the game's own kind, so Sodium draws the model its fast way), with a
 * pose stack of this mod, and into the game's buffer only when the model came through whole. It is handed the colour the model itself was handed on with, so a layer that fades (the
 * warden's heart) fades its mark with it. Only while the world is drawn, never for a creature shown in a menu.</p>
 *
 * <p>"Only in the dark": the mark draw is given the creature's real sky light and no block light, so the shader
 * reads from the game's light map how bright the place is without any lamp, the same value the terrain uses. (The
 * glowing layers themselves are drawn at full light, which would read as daylight everywhere.)</p>
 */
public final class BloomCreatureGlow {
    private static final Logger LOG = LoggerFactory.getLogger("Presentation Tweaks / Bloom");
    private static volatile boolean failure = false;
    /** For the second drawing of a model: never the game's own pose stack. Render thread only. */
    private static final PoseStack MARK_POSE = new PoseStack();
    /** Sodium's bulk writer is not there for the mark's buffers: no mob glows, and that is said once. */
    private static boolean noWriter = false;

    private BloomCreatureGlow() {}

    /** Whether creature models get a mark draw in the frame being drawn. */
    public static boolean on() {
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
        BloomCreaturePipeline.reset();
    }

    /**
     * The mark draw type for one model the game is buffering, or null for no mark. {@code type} is the draw type
     * the model was handed on with, {@code state} what it was handed on for (a creature's drawing state, or
     * anything else for other models).
     */
    public static RenderType markType(RenderType type, Object state) {
        if (type == null || type.isOutline()) return null;
        String name = ((BloomTypeInfoAccessor) type).presentationTweaks$name();
        if (name == null || name.startsWith("pt_bloom")) return null;
        Identifier texture = texture(type);
        if (texture == null) return null;
        boolean layer = name.equals("eyes") || name.equals("entity_translucent_emissive");
        if (!layer && !allowsPackMark(name)) return null;
        // With Entity Texture Features: while one of its per-mob layer overrides is in force it hands out another
        // draw type than the one asked for (its hook on the game's getVertexBuilder), and the mark would land in a
        // layer that is drawn. No mark for such a mob, and none where that cannot be told.
        // (An emissive question that failed does not count here: the overrides are read another way, which answers
        // "cannot be told" by itself. The game's own glowing layers go on; only the pack textures stop.)
        if (redirectedLayer(state)) return null;
        // A layer of the game: the mark follows that layer's own draw type (which faces it leaves out, below which
        // texture alpha it draws nothing; both differ between the two kinds and between game versions). A pack's
        // texture: the other mod's draw type is not known here, so its usual one is taken.
        if (layer) return BloomCreaturePipeline.type(texture, BloomDark.test(), type);
        Identifier glow = packEmissive(state, texture);
        return glow == null ? null : BloomCreaturePipeline.type(glow, BloomDark.test(), null);
    }

    /**
     * Draws the model once more, into this mod's own buffer, with the model's pose on this mod's own pose stack.
     * True if the model came through and its mesh is whole quads. False if the model failed (the creature glow is
     * then off until the resources are loaded again), left nothing, or if Sodium's writer is not there; the game's
     * pose stack and buffers have not been touched in any case.
     */
    public static boolean record(Model<?> model, PoseStack.Pose pose, int light, int overlay, int colour) {
        if (pose == null || (colour >>> 24) == 0) return false;
        try {
            VertexConsumer mesh = BloomCreatureMarkMesh.begin();
            if (mesh == null) {
                if (!BloomCreatureMarkMesh.supported()) noWriter();
                return false;
            }
            // a model that failed last time may have left poses on the stack
            while (!MARK_POSE.isEmpty()) MARK_POSE.popPose();
            MARK_POSE.last().set(pose);
            model.renderToBuffer(MARK_POSE, mesh, light, overlay, colour);
            return BloomCreatureMarkMesh.finish();
        } catch (RuntimeException error) {
            BloomCreatureMarkMesh.abandon();
            failed(error);
            return false;
        }
    }

    /**
     * Copies the model drawn by {@link #record} into the mark draw's buffer, in one block. If that buffer has no
     * writer of Sodium's, nothing is written and the mob glow stays off: there is no slower way round. A model that
     * is not there any more (the resources were loaded in between) is not that case.
     */
    public static void copyTo(VertexConsumer marks) {
        if (!BloomCreatureMarkMesh.copyTo(marks)) noWriter();
    }

    /**
     * Lets go of a recorded model that was not copied on: the game's buffer could not be had, or the copy failed.
     * Nothing to do after a copy.
     */
    public static void discard() {
        BloomCreatureMarkMesh.discard();
    }

    /** The renderer is closed, or no world is there: the buffer the models are recorded into is given back. */
    public static void released() {
        BloomCreatureMarkMesh.abandon();
    }

    private static void noWriter() {
        if (!noWriter) LOG.warn("Sodium's bulk vertex writer is not there for the mob mark draw; mobs do not glow");
        noWriter = true;
    }

    private static boolean allowsPackMark(String name) {
        return (name.startsWith("entity_") || name.startsWith("armor_")) && BloomSettings.packTextures();
    }

    /** Whether Entity Texture Features hands out another draw type for this mob, or that cannot be told. */
    private static boolean redirectedLayer(Object state) {
        return EtfMobs.redirectedLayer(state, Identifier.class);
    }

    /**
     * The light the mark draw is given: the creature's sky light, no block light. The glowing layers are handed on
     * at full light, so a creature's own state is asked first.
     */
    public static int markLight(Object state, int handedOn) {
        int light = state instanceof EntityRenderState creature ? creature.lightCoords : handedOn;
        return ((light >> 20) & 0xF) << 20;
    }

    /** The texture bound as Sampler0 of a draw type, or null. */
    private static Identifier texture(RenderType type) {
        Object setup = ((BloomTypeInfoAccessor) type).presentationTweaks$setup();
        if (setup == null) return null;
        Map<?, ?> textures = ((BloomSetupAccessor) setup).presentationTweaks$textures();
        Object binding = textures == null ? null : textures.get("Sampler0");
        return binding == null ? null : ((BloomTextureBindingAccessor) binding).presentationTweaks$location();
    }

    /** What Entity Texture Features says about this creature and texture, or null. */
    private static Identifier packEmissive(Object state, Identifier texture) {
        if (EtfMobs.failure() || !(state instanceof BloomCreatureState creature)) return null;
        int id = creature.presentationTweaks$entityId();
        ClientLevel level = Minecraft.getInstance().level;
        Entity entity = id < 0 || level == null ? null : level.getEntity(id);
        if (entity == null) return null;
        return (Identifier) EtfMobs.emissive(entity, state, texture, Identifier.class);
    }
}
