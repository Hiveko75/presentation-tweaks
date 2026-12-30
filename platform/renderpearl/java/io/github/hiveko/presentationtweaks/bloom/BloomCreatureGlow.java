package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import io.github.hiveko.presentationtweaks.mixin.bloom.BloomSetupAccessor;
import io.github.hiveko.presentationtweaks.mixin.bloom.BloomTextureBindingAccessor;
import io.github.hiveko.presentationtweaks.mixin.bloom.BloomTypeInfoAccessor;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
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
 * creature's key ({@link #packEmissiveDrawn}). Nothing inside that mod is hooked, and it is looked up by name, so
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
    private static final String ETF_MOD = "entity_texture_features";
    private static volatile boolean failure = false;
    /** Entity Texture Features' question, or null: the mod is not there, or the method is not as expected. */
    private static MethodHandle etfEmissive;
    /** Its settings object, the two settings read from it, its state for a drawing state or creature, that state's key. */
    private static MethodHandle etfConfig = null;
    private static MethodHandle etfSwitch = null;
    private static MethodHandle etfByCreature = null;
    private static MethodHandle etfByLayer = null;
    private static MethodHandle etfState = null;
    private static MethodHandle etfKey = null;
    private static boolean etfLooked = false;
    private static boolean etfFailure;
    private static final boolean ETF_INSTALLED = FabricLoader.getInstance().isModLoaded(ETF_MOD);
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
        etfFailure = false;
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

    /**
     * Whether Entity Texture Features has a layer override for this mob: its own rule
     * ({@code ETFConfig.getRenderLayerOverride}), read from its public settings object with the state it keeps on
     * the game's drawing state. Yes also where that cannot be told (a list with entries, and no state or key for
     * this mob, or anything that is not as expected).
     */
    private static boolean redirectedLayer(Object state) {
        return ETF_INSTALLED && (etf() == null || layerOverridden(state));
    }

    private static boolean layerOverridden(Object drawingState) {
        try {
            Object config = etfConfig.invoke();
            if (config == null) return true;
            if (!(etfByLayer.invoke(config) instanceof Map<?, ?> byLayer)) return true;
            if (byLayer.isEmpty()) return false;
            Object state = etfState.invoke(drawingState);
            String key = state == null ? null : (String) etfKey.invoke(state);
            return key == null || byLayer.get(key) != null;
        } catch (Throwable error) {
            return true;
        }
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
        if (etfFailure || !(state instanceof BloomCreatureState creature)) return null;
        MethodHandle ask = etf();
        if (ask == null) return null;
        int id = creature.presentationTweaks$entityId();
        ClientLevel level = Minecraft.getInstance().level;
        Entity entity = id < 0 || level == null ? null : level.getEntity(id);
        if (entity == null) return null;
        try {
            if (!packEmissiveDrawn(state)) return null;
            return (Identifier) ask.invoke(entity, texture);
        } catch (Throwable error) {
            // the other mod's own trouble: its part stays off, the game's own glowing parts go on
            etfFailure = true;
            LOG.error("Entity Texture Features could not be asked for emissive textures; that part of the creature glow is off until the resources are loaded again", error);
            return null;
        }
    }

    /**
     * Whether Entity Texture Features draws emissive textures for this creature at all: its own rule
     * ({@code ETFConfig.canDoEmissiveTextures}), read from the same public settings object, with the state that
     * mod keeps on the game's drawing state. Its per-creature list decides where it has an entry for the
     * creature's key; otherwise its general switch does. Anything that is not as expected answers no, and so does
     * a list with entries when the mob has no state or key to look up. This says what that mod is set to do, not
     * what it drew: a mark is still possible where it had a glow texture and drew none for another reason.
     */
    private static boolean packEmissiveDrawn(Object drawingState) throws Throwable {
        Object config = etfConfig.invoke();
        if (config == null) return false;
        boolean general = (boolean) etfSwitch.invoke(config);
        if (!(etfByCreature.invoke(config) instanceof Map<?, ?> byCreature)) return false;
        if (byCreature.isEmpty()) return general;
        Object state = etfState.invoke(drawingState);
        String key = state == null ? null : (String) etfKey.invoke(state);
        // the list has entries and this mob cannot be looked up in it: not known, so no mark
        if (key == null) return false;
        if (!byCreature.containsKey(key)) return general;
        return Boolean.TRUE.equals(byCreature.get(key));
    }

    private static MethodHandle etf() {
        if (!etfLooked) {
            etfLooked = true;
            if (FabricLoader.getInstance().isModLoaded(ETF_MOD)) {
                try {
                    // all of it or none: without the other mod's own rule its glow textures are not asked for
                    MethodHandles.Lookup lookup = MethodHandles.publicLookup();
                    Class<?> api = Class.forName("traben.entity_texture_features.ETFApi");
                    Class<?> config = Class.forName("traben.entity_texture_features.config.ETFConfig");
                    Class<?> state = Class.forName("traben.entity_texture_features.features.state.ETFEntityRenderState");
                    MethodHandle settings = lookup.findStatic(api, "getETFConfigObject", MethodType.methodType(config))
                            .asType(MethodType.methodType(Object.class));
                    MethodHandle general = lookup.unreflectGetter(config.getField("enableEmissiveTextures"))
                            .asType(MethodType.methodType(boolean.class, Object.class));
                    MethodHandle byCreature = lookup.unreflectGetter(config.getField("entityEmissiveOverrides"))
                            .asType(MethodType.methodType(Object.class, Object.class));
                    MethodHandle byLayer = lookup.unreflectGetter(config.getField("entityRenderLayerOverrides"))
                            .asType(MethodType.methodType(Object.class, Object.class));
                    MethodHandle stateOf = lookup.findStatic(api, "stateOfEntityOrEntityState", MethodType.methodType(state, Object.class))
                            .asType(MethodType.methodType(Object.class, Object.class));
                    MethodHandle key = lookup.findVirtual(state, "entityKey", MethodType.methodType(String.class))
                            .asType(MethodType.methodType(String.class, Object.class));
                    MethodHandle emissive = lookup.findStatic(api, "getCurrentETFEmissiveTextureOfEntityOrNull",
                            MethodType.methodType(Identifier.class, Entity.class, Identifier.class));
                    etfConfig = settings;
                    etfSwitch = general;
                    etfByCreature = byCreature;
                    etfByLayer = byLayer;
                    etfState = stateOf;
                    etfKey = key;
                    etfEmissive = emissive;
                } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                    LOG.warn("Entity Texture Features is installed but its interface is not as expected; mobs do not glow, because it cannot be told whether that mod redirects the mark draw", error);
                }
            }
        }
        return etfEmissive;
    }
}
