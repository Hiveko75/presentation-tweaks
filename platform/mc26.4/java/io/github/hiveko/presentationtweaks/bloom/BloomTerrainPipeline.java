package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import net.minecraft.client.renderer.ShaderDefines;
import java.util.Map;
import java.util.WeakHashMap;

/** One variant per original pipeline; unchanged color/depth/bindings except shader define. */
public final class BloomTerrainPipeline extends RenderPipeline {
    private static final ShaderDefines MARK = ShaderDefines.builder().define("PT_BLOOM").build();
    private static final Map<RenderPipeline, RenderPipeline> VARIANTS = new WeakHashMap<>();

    private BloomTerrainPipeline(RenderPipeline base) {
        super(base.getLocation().withSuffix("_pt_bloom"), base.getShaders(), base.getShaderDefines().withOverrides(MARK),
                base.getBindGroupLayouts(), base.getColorTargetStates().toArray(ColorTargetState[]::new),
                base.getDepthStencilState(), base.getPolygonMode(), base.isCull(),
                base.getVertexFormatBindings().toArray(VertexFormat[]::new), base.getPrimitiveTopology(),
                base.pushConstantSize());
    }

    public static RenderPipeline select(RenderPipeline base) {
        if (!BloomPass.marking() || base == null || base.getColorTargetStates().size() != 1
                || base.getColorTargetStates().getFirst().blendFunction().isPresent()
                || !base.getColorTargetStates().getFirst().writeAlpha()
                || base.getShaderDefines().flags().contains("OIT")) return base;
        var id = base.getShaders().get(ShaderType.FRAGMENT);
        if (id == null || !id.getNamespace().equals("sodium") || !id.getPath().endsWith("block_layer_opaque")) return base;
        return VARIANTS.computeIfAbsent(base, BloomTerrainPipeline::new);
    }
}
