package io.github.hiveko.presentationtweaks.bloom;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.entity.Entity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Bloom: what Entity Texture Features is asked about a mob, through its public interface, by name. Its name for a
 * texture's address is the game's, which differs between Minecraft versions, so the caller hands that class in.
 * {@code state} is what that mod keeps its own state on: the game's drawing state, or on Minecraft 1.21.1, which has
 * none, the mob itself.
 */
final class EtfMobs {
    private static final Logger LOG = LoggerFactory.getLogger("Presentation Tweaks / Bloom");
    private static final String ETF_MOD = "entity_texture_features";
    private static final boolean INSTALLED = FabricLoader.getInstance().isModLoaded(ETF_MOD);
    /** Entity Texture Features' question, or null: the mod is not there, or the method is not as expected. */
    private static MethodHandle etfEmissive;
    /** Its settings object, the settings read from it, its state for a drawing state or creature, that state's key. */
    private static MethodHandle etfConfig = null;
    private static MethodHandle etfSwitch = null;
    private static MethodHandle etfByCreature = null;
    private static MethodHandle etfByLayer = null;
    private static MethodHandle etfState = null;
    private static MethodHandle etfKey = null;
    private static boolean etfLooked = false;
    private static boolean etfFailure;

    private EtfMobs() {}

    /** The resources were loaded again: a question that failed is asked again. */
    static void reloaded() { etfFailure = false; }

    static boolean failure() { return etfFailure; }

    /**
     * Whether Entity Texture Features has a layer override for this mob: its own rule
     * ({@code ETFConfig.getRenderLayerOverride}), read from its public settings object with the state it keeps on
     * the game's drawing state. Yes also where that cannot be told (a list with entries, and no state or key for
     * this mob, or anything that is not as expected).
     */
    static boolean redirectedLayer(Object state, Class<?> texture) {
        return INSTALLED && (etf(texture) == null || layerOverridden(state));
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

    /** What Entity Texture Features says about this creature and texture, or null. */
    static Object emissive(Entity entity, Object state, Object texture, Class<?> type) {
        if (etfFailure) return null;
        MethodHandle ask = etf(type);
        if (ask == null) return null;
        try {
            if (!packEmissiveDrawn(state)) return null;
            return ask.invoke(entity, texture);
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

    private static MethodHandle etf(Class<?> texture) {
        if (!etfLooked) {
            etfLooked = true;
            if (INSTALLED) {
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
                            MethodType.methodType(texture, Entity.class, texture))
                            .asType(MethodType.methodType(Object.class, Entity.class, Object.class));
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
