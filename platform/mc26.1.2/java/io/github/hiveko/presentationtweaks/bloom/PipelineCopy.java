package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import java.util.Optional;

/** A copy of one of the game's pipelines with a {@link PipelineChange}. Minecraft 26.1's way to describe one. */
class PipelineCopy extends RenderPipeline {
    PipelineCopy(RenderPipeline base, PipelineChange change) {
        super(base.getLocation().withSuffix(change.suffix()), base.getVertexShader(),
                change.fragment() == null ? base.getFragmentShader() : change.fragment(),
                change.defines() == null ? base.getShaderDefines() : base.getShaderDefines().withOverrides(change.defines()),
                change.samplers(base.getSamplers()), base.getUniforms(), target(base, change), depth(base, change), base.getPolygonMode(), change.cull(),
                base.getVertexFormat(), base.getVertexFormatMode(), base.getSortKey());
    }

    private static ColorTargetState target(RenderPipeline base, PipelineChange change) {
        ColorTargetState state = base.getColorTargetState();
        if (change.format() == null) return state;
        return new ColorTargetState(change.blend(), change.markOnly() ? ColorTargetState.WRITE_ALPHA : state.writeMask());
    }

    private static DepthStencilState depth(RenderPipeline base, PipelineChange change) {
        DepthStencilState state = base.getDepthStencilState();
        return change.markOnly() ? new DepthStencilState(state.depthTest(), false, state.depthBiasScaleFactor(), state.depthBiasConstant()) : state;
    }

    /** Whether it lets the alpha through. */
    static boolean writesAlpha(RenderPipeline pipeline) {
        return pipeline.getColorTargetState().writeAlpha();
    }

    static Optional<BlendFunction> blend(RenderPipeline pipeline) {
        return pipeline.getColorTargetState().blendFunction();
    }

    /** Whether a mark draw can follow it: a depth test. */
    static boolean markable(RenderPipeline pipeline) {
        return pipeline.getDepthStencilState() != null;
    }
}
