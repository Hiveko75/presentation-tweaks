package io.github.hiveko.presentationtweaks.bloom;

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
 * model's texture right now. Nothing inside that mod is hooked, and it is looked up by name, so this mod is built
 * without it.</p>
 *
 * <p>How: as for items ({@link BloomItemGlow}). The model is drawn as it always is; then the game's model
 * buffering hands the same model on once more, into a draw that writes only the bloom's mark where the glow texture
 * is bright ({@code BloomCreaturePipeline}, {@code core/bloom_creature_mark.fsh}). Only while the world is drawn,
 * never for a creature shown in a menu.</p>
 *
 * <p>"Only in the dark": the mark draw is given the creature's real sky light and no block light, so the shader
 * reads from the game's light map how bright the place is without any lamp, the same value the terrain uses. (The
 * glowing layers themselves are drawn at full light, which would read as daylight everywhere.)</p>
 */
public final class BloomCreatureGlow {
    private static final Logger LOG = LoggerFactory.getLogger("Presentation Tweaks / Bloom");
    private static final String ETF_MOD = "entity_texture_features";
    private static volatile boolean failure;
    /** Entity Texture Features' question, or null: the mod is not there, or the method is not as expected. */
    private static MethodHandle etfEmissive;
    private static boolean etfLooked;
    private static boolean etfFailure;

    private BloomCreatureGlow() {}

    /** Whether creature models get a mark draw in the frame being drawn. */
    public static boolean on() {
        return !failure && BloomSettings.creatures() && BloomPass.marking() && BloomItemGlow.inWorld();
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
        Identifier glow;
        if (name.equals("eyes") || name.equals("entity_translucent_emissive")) glow = texture;
        else if (name.startsWith("entity_") || name.startsWith("armor_")) glow = packEmissive(state, texture);
        else return null;
        return glow == null ? null : BloomCreaturePipeline.type(glow, BloomDark.test());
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
            return (Identifier) ask.invoke(entity, texture);
        } catch (Throwable error) {
            // the other mod's own trouble: its part stays off, the game's own glowing parts go on
            etfFailure = true;
            LOG.error("Entity Texture Features could not be asked for emissive textures; that part of the creature glow is off until the resources are loaded again", error);
            return null;
        }
    }

    private static MethodHandle etf() {
        if (!etfLooked) {
            etfLooked = true;
            if (FabricLoader.getInstance().isModLoaded(ETF_MOD)) {
                try {
                    Class<?> api = Class.forName("traben.entity_texture_features.ETFApi");
                    etfEmissive = MethodHandles.publicLookup().findStatic(api, "getCurrentETFEmissiveTextureOfEntityOrNull",
                            MethodType.methodType(Identifier.class, Entity.class, Identifier.class));
                } catch (ReflectiveOperationException | LinkageError error) {
                    LOG.warn("Entity Texture Features is installed but its emissive texture question was not found; packs' creature glow textures do not glow", error);
                }
            }
        }
        return etfEmissive;
    }
}
