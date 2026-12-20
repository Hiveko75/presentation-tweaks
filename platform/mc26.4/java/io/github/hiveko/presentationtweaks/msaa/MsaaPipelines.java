package io.github.hiveko.presentationtweaks.msaa;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import io.github.hiveko.presentationtweaks.mixin.msaa.RenderPipelineInvoker;
import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.resources.Identifier;

import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A Vulkan pipeline is built for one sample count. For a multisampled pass each pipeline the game sets is swapped
 * for a copy of itself under another name; the compile hook reads the sample count from that name.
 *
 * <p>After Salt's Anti Aliasing ({@code VulkanMsaaPipelineVariants}; Salt and Fries, MIT), without alpha to coverage
 * and the hand's sample shading. See msaa-LICENSE.txt.
 */
public final class MsaaPipelines {
    private static final Map<RenderPipeline, Map<Integer, RenderPipeline>> VARIANTS = new IdentityHashMap<>();
    private static final Map<CompiledRenderPipeline, RenderPipeline> SOURCES =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<String, Integer> SAMPLES_BY_NAME = new ConcurrentHashMap<>();

    private MsaaPipelines() {}

    /** For the pipeline builder hook: which pipeline description a compiled pipeline came from. */
    public static CompiledRenderPipeline remember(RenderPipeline source, CompiledRenderPipeline compiled) {
        if (compiled != null && source != null) SOURCES.put(compiled, source);
        return compiled;
    }

    /** For the render pass hook: the pipeline to really set in a pass with {@code samples} samples. */
    public static CompiledRenderPipeline forSamples(CompiledRenderPipeline compiled, int samples,
            RenderPassLayout.Subpass subpass) {
        if (samples <= 1 || compiled == null) return compiled;
        RenderPipeline source = SOURCES.get(compiled);
        if (source == null) {
            throw new IllegalStateException("Presentation Tweaks MSAA: no description known for pipeline " + compiled
                    + ", so no " + samples + "x copy of it can be built");
        }
        if (SAMPLES_BY_NAME.containsKey(source.getLocation().toString())) return compiled; // already a copy
        return RenderSystem.getCompiledPipeline(variant(source, samples), subpass);
    }

    /** For the compile hook: the sample count a pipeline of this name is built with. */
    public static int samplesFor(String pipelineName, int original) {
        Integer samples = SAMPLES_BY_NAME.get(pipelineName);
        return samples == null ? original : samples;
    }

    private static RenderPipeline variant(RenderPipeline pipeline, int samples) {
        synchronized (VARIANTS) {
            return VARIANTS.computeIfAbsent(pipeline, ignored -> new HashMap<>())
                    .computeIfAbsent(samples, count -> create(pipeline, count));
        }
    }

    private static RenderPipeline create(RenderPipeline pipeline, int samples) {
        Identifier location = pipeline.getLocation();
        Identifier copy = Identifier.fromNamespaceAndPath(location.getNamespace(),
                location.getPath() + "_presentation_tweaks_msaa_" + samples + "x");
        SAMPLES_BY_NAME.put(copy.toString(), samples);
        ShaderDefines defines = pipeline.getShaderDefines();
        return RenderPipelineInvoker.presentationTweaks$create(
                copy,
                Map.copyOf(pipeline.getShaders()),
                new ShaderDefines(Map.copyOf(defines.values()), Set.copyOf(defines.flags())),
                List.copyOf(pipeline.getBindGroupLayouts()),
                pipeline.getColorTargetStates().toArray(ColorTargetState[]::new),
                pipeline.getDepthStencilState(),
                pipeline.getPolygonMode(),
                pipeline.isCull(),
                pipeline.getVertexFormatBindings().toArray(VertexFormat[]::new),
                pipeline.getPrimitiveTopology(),
                pipeline.pushConstantSize());
    }
}
