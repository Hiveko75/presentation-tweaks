package traben.entity_texture_features.config;

import java.util.Map;

/** Minimal reflective API used by the compatibility tests. */
public final class ETFConfig {
    public boolean enableEmissiveTextures;
    public Map<String, Boolean> entityEmissiveOverrides = Map.of();
    public Map<String, String> entityRenderLayerOverrides = Map.of();
}
