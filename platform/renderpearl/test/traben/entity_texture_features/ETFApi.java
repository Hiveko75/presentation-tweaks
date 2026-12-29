package traben.entity_texture_features;

import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import traben.entity_texture_features.config.ETFConfig;
import traben.entity_texture_features.features.state.ETFEntityRenderState;

/** A configurable provider for testing the reflective ETF contract without loading another mod. */
public final class ETFApi {
    public static ETFConfig config;
    public static ETFEntityRenderState state;
    public static boolean broken;

    private ETFApi() {}

    public static ETFConfig getETFConfigObject() {
        return config;
    }

    public static ETFEntityRenderState stateOfEntityOrEntityState(Object drawing) {
        return drawing == null ? null : state;
    }

    public static Identifier getCurrentETFEmissiveTextureOfEntityOrNull(Entity entity, Identifier base) {
        if (broken) throw new IllegalStateException("pack lookup unavailable");
        return base.withSuffix("_emissive");
    }
}
