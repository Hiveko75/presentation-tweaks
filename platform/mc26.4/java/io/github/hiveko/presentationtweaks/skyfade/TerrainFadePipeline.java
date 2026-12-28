package io.github.hiveko.presentationtweaks.skyfade;

import java.util.Map;
import java.util.WeakHashMap;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.resources.Identifier;

/** Render thread only. Keep the original program for paused frames and reuse one variant per Sodium pipeline. */
public final class TerrainFadePipeline extends RenderPipeline {
    private static final ShaderDefines FADE = ShaderDefines.builder().define("PT_SKY_FADE").build();
    private static final Map<RenderPipeline, TerrainFadePipeline> variants = new WeakHashMap<>();

    private TerrainFadePipeline(RenderPipeline base) {
        super(base.getLocation().withSuffix("_pt_sky_fade"), base.getShaders(),
                base.getShaderDefines().withOverrides(FADE), base.getBindGroupLayouts(),
                base.getColorTargetStates().toArray(ColorTargetState[]::new), base.getDepthStencilState(),
                base.getPolygonMode(), base.isCull(), base.getVertexFormatBindings().toArray(VertexFormat[]::new),
                base.getPrimitiveTopology(), base.pushConstantSize());
    }

    public static RenderPipeline select(RenderPipeline base) {
        return base != null && SkyFade.active() ? variant(base) : base;
    }

    /** The same cached variant can be prepared while Voxy temporarily pauses the fade. */
    static RenderPipeline variant(RenderPipeline base) {
        if (!base.getShaderDefines().flags().contains("IMPROVED_FOG")) return base;
        Identifier fragment = base.getShaders().get(ShaderType.FRAGMENT);
        if (fragment == null || !"sodium".equals(fragment.getNamespace())
                || !fragment.getPath().startsWith("blocks/block_layer_opaque")) return base;
        return variants.computeIfAbsent(base, TerrainFadePipeline::new);
    }
}
