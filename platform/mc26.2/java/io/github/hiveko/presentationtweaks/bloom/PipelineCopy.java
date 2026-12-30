package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** A copy of one of the game's pipelines with a {@link PipelineChange}. Minecraft 26.2's way to describe one. */
class PipelineCopy extends RenderPipeline {
    PipelineCopy(RenderPipeline base, PipelineChange change) {
        super(base.getLocation().withSuffix(change.suffix()), base.getVertexShader(),
                change.fragment() == null ? base.getFragmentShader() : change.fragment(),
                change.defines() == null ? base.getShaderDefines() : base.getShaderDefines().withOverrides(change.defines()),
                layouts(base, change), targets(base, change), depth(base, change), base.getPolygonMode(), change.cull(),
                base.getVertexFormatBindings(), base.getPrimitiveTopology(), base.getSortKey());
    }

    /**
     * On OpenGL without the pictures the mark does not read (see {@link PipelineChange#samplers}). Vulkan compiles
     * each stage on its own and wants every picture the vertex stage names, read or not.
     */
    private static List<BindGroupLayout> layouts(RenderPipeline base, PipelineChange change) {
        List<BindGroupLayout> original = base.getBindGroupLayouts();
        GpuDevice device = RenderSystem.tryGetDevice();
        if (!change.markOnly() || device == null || !device.getDeviceInfo().backendName().equals("OpenGL")) return original;
        List<BindGroupLayout> layouts = new ArrayList<>();
        for (BindGroupLayout layout : original) {
            BindGroupLayout.Builder copy = BindGroupLayout.builder();
            change.samplers(layout.getSamplers()).forEach(copy::withSampler);
            for (var uniform : layout.getUniforms()) {
                if (uniform.gpuFormat() == null) copy.withUniform(uniform.name(), uniform.type());
                else copy.withUniform(uniform.name(), uniform.type(), uniform.gpuFormat());
            }
            layouts.add(copy.build());
        }
        return layouts;
    }

    private static ColorTargetState[] targets(RenderPipeline base, PipelineChange change) {
        // the game compares the format named here with the picture's own when the pipeline is set
        if (change.format() == null) return base.getColorTargetStates();
        ColorTargetState state = base.getColorTargetStates()[0];
        return new ColorTargetState[] {new ColorTargetState(change.blend(), change.format().token(),
                change.markOnly() ? ColorTargetState.WRITE_ALPHA : state.writeMask())};
    }

    private static DepthStencilState depth(RenderPipeline base, PipelineChange change) {
        DepthStencilState state = base.getDepthStencilState();
        return change.markOnly() ? new DepthStencilState(state.depthTest(), false) : state;
    }

    /** Whether it draws into exactly one picture and lets the alpha through. */
    static boolean writesAlpha(RenderPipeline pipeline) {
        ColorTargetState[] states = pipeline.getColorTargetStates();
        return states.length == 1 && states[0].writeAlpha();
    }

    static Optional<BlendFunction> blend(RenderPipeline pipeline) {
        return pipeline.getColorTargetStates()[0].blendFunction();
    }

    /** Whether a mark draw can follow it: one picture, and a depth test. */
    static boolean markable(RenderPipeline pipeline) {
        return pipeline.getColorTargetStates().length == 1 && pipeline.getDepthStencilState() != null;
    }
}
