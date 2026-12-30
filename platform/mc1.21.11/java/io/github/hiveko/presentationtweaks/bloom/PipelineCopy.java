package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import java.util.Optional;

/** A copy of one of the game's pipelines with a {@link PipelineChange}. Minecraft 1.21.11's way to describe one. */
class PipelineCopy extends RenderPipeline {
    PipelineCopy(RenderPipeline base, PipelineChange change) {
        super(base.getLocation().withSuffix(change.suffix()), base.getVertexShader(),
                change.fragment() == null ? base.getFragmentShader() : change.fragment(),
                change.defines() == null ? base.getShaderDefines() : base.getShaderDefines().withOverrides(change.defines()),
                change.samplers(base.getSamplers()), base.getUniforms(), change.format() == null ? base.getBlendFunction() : change.blend(),
                base.getDepthTestFunction(), base.getPolygonMode(), change.cull(),
                !change.markOnly() && base.isWriteColor(), change.markOnly() || base.isWriteAlpha(),
                !change.markOnly() && base.isWriteDepth(), base.getColorLogic(), base.getVertexFormat(), base.getVertexFormatMode(),
                base.getDepthBiasScaleFactor(), base.getDepthBiasConstant(), base.getSortKey());
    }

    /** Whether it lets the alpha through. */
    static boolean writesAlpha(RenderPipeline pipeline) {
        return pipeline.isWriteAlpha();
    }

    static Optional<BlendFunction> blend(RenderPipeline pipeline) {
        return pipeline.getBlendFunction();
    }

    /** Whether a mark draw can follow it: a depth test. */
    static boolean markable(RenderPipeline pipeline) {
        return pipeline.getDepthTestFunction() != DepthTestFunction.NO_DEPTH_TEST;
    }
}
