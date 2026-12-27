package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import net.minecraft.client.renderer.ShaderDefines;
import java.util.Map;
import java.util.WeakHashMap;

/** One variant per original pipeline; unchanged color/depth/bindings except shader define. */
public final class BloomTerrainPipeline extends RenderPipeline {
    private static final ShaderDefines MARK = ShaderDefines.builder().define("PT_BLOOM").build();
    private static final Map<RenderPipeline, RenderPipeline> VARIANTS_16 = new WeakHashMap<>();
    private static final Map<RenderPipeline, RenderPipeline> VARIANTS_32 = new WeakHashMap<>();

    private BloomTerrainPipeline(RenderPipeline base, GpuFormat format) {
        super(base.getLocation().withSuffix("_pt_bloom_" + format.name().toLowerCase(java.util.Locale.ROOT)), base.getShaders(), base.getShaderDefines().withOverrides(MARK),
                base.getBindGroupLayouts(), new ColorTargetState[]{new ColorTargetState(base.getColorTargetStates().getFirst().blendFunction(), format, base.getColorTargetStates().getFirst().writeMask())},
                base.getDepthStencilState(), base.getPolygonMode(), base.isCull(),
                base.getVertexFormatBindings().toArray(VertexFormat[]::new), base.getPrimitiveTopology(),
                base.pushConstantSize(), base.getSortKey());
    }

    /**
     * A pipeline of an Improved Transparency stage. Sodium names its defines for them OIT_ACCUMULATE and
     * OIT_ALPHA_ONLY (0.9.4); any define that starts with OIT counts, as a flag or with a value.
     */
    private static boolean transparency(ShaderDefines defines) {
        for (String name : defines.flags()) if (name.startsWith("OIT")) return true;
        for (String name : defines.values().keySet()) if (name.startsWith("OIT")) return true;
        return false;
    }

    public static RenderPipeline select(RenderPipeline base) {
        if (!BloomPass.marking() || base == null || base.getColorTargetStates().size() != 1
                || base.getColorTargetStates().getFirst().blendFunction().isPresent()
                || !base.getColorTargetStates().getFirst().writeAlpha()
                || transparency(base.getShaderDefines())) return base;
        var id = base.getShaders().get(ShaderType.FRAGMENT);
        if (id == null || !id.getNamespace().equals("sodium") || !id.getPath().endsWith("block_layer_opaque")) return base;
        GpuFormat format = BloomPass.format();
        return (format == GpuFormat.RGBA32_FLOAT ? VARIANTS_32 : VARIANTS_16).computeIfAbsent(base, p -> new BloomTerrainPipeline(p, format));
    }
}
