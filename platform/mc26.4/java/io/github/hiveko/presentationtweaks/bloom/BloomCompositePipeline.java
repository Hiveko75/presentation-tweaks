package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import java.util.Optional;

/**
 * One half of the game's last Improved Transparency step: the same shaders, blend and depth rule, writing only the
 * colour or only the depth. Both halves together leave what the game's one draw leaves (see {@link SeeThroughMarks}).
 */
final class BloomCompositePipeline extends RenderPipeline {
    BloomCompositePipeline(RenderPipeline base, boolean depth) {
        super(base.getLocation().withSuffix(depth ? "_pt_bloom_depth" : "_pt_bloom_colour"), base.getShaders(),
                base.getShaderDefines(), base.getBindGroupLayouts(),
                depth ? new ColorTargetState[]{new ColorTargetState(Optional.empty(), ColorTargetState.WRITE_NONE)}
                        : base.getColorTargetStates().toArray(ColorTargetState[]::new),
                depth ? base.getDepthStencilState() : new DepthStencilState(base.getDepthStencilState().depthTest(), false),
                base.getPolygonMode(), base.isCull(), base.getVertexFormatBindings().toArray(VertexFormat[]::new),
                base.getPrimitiveTopology(), base.pushConstantSize());
    }
}
