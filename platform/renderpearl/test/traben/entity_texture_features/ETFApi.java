package traben.entity_texture_features;

import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import traben.entity_texture_features.config.ETFConfig;
import traben.entity_texture_features.features.state.ETFEntityRenderState;

/** A configurable provider for testing the reflective ETF contract without loading another mod. */
public final class ETFApi {
    private static ETFConfig config;
    private static ETFEntityRenderState state;
    private static boolean broken;

    public static void settings(ETFConfig value) {
        config = value;
    }

    public static void drawing(ETFEntityRenderState value) {
        state = value;
    }

    public static void unavailable(boolean value) {
        broken = value;
    }

    private ETFApi() {}

    public static ETFConfig getETFConfigObject() {
        if (config == null) return null;
        var snapshot = new ETFConfig();
        snapshot.enableEmissiveTextures = config.enableEmissiveTextures;
        snapshot.entityEmissiveOverrides = config.entityEmissiveOverrides;
        snapshot.entityRenderLayerOverrides = config.entityRenderLayerOverrides;
        return snapshot;
    }

    public static ETFEntityRenderState stateOfEntityOrEntityState(Object drawing) {
        return drawing == null ? null : state;
    }

    public static Identifier getCurrentETFEmissiveTextureOfEntityOrNull(Entity entity, Identifier base) {
        if (broken) throw new IllegalStateException("pack lookup unavailable");
        return base.withSuffix("_emissive");
    }
}
