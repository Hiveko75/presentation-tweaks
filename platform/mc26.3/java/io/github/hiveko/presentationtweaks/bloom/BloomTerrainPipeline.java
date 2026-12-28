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
    /** With the "only in the dark" switch on: the mark fades by how bright the surroundings are. */
    private static final ShaderDefines MARK_DARK = ShaderDefines.builder().define("PT_BLOOM").define("PT_BLOOM_DARK").build();
    private static final Map<RenderPipeline, RenderPipeline> VARIANTS_16 = new WeakHashMap<>();
    private static final Map<RenderPipeline, RenderPipeline> VARIANTS_32 = new WeakHashMap<>();
    private static final Map<RenderPipeline, RenderPipeline> DARK_VARIANTS_16 = new WeakHashMap<>();
    private static final Map<RenderPipeline, RenderPipeline> DARK_VARIANTS_32 = new WeakHashMap<>();

    private BloomTerrainPipeline(RenderPipeline base, GpuFormat format, boolean dark) {
        super(base.getLocation().withSuffix((dark ? "_pt_bloom_dark_" : "_pt_bloom_") + format.name().toLowerCase(java.util.Locale.ROOT)),
                base.getShaders(), base.getShaderDefines().withOverrides(dark ? MARK_DARK : MARK),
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
        return BloomPass.marking() ? variant(base, BloomPass.format()) : base;
    }

    /** Same cache as a marked draw. Preparation never enables marking or creates render targets. */
    static RenderPipeline variant(RenderPipeline base, GpuFormat format) {
        if (base == null || base.getColorTargetStates().size() != 1
                || base.getColorTargetStates().getFirst().blendFunction().isPresent()
                || !base.getColorTargetStates().getFirst().writeAlpha()
                || transparency(base.getShaderDefines())) return base;
        var id = base.getShaders().get(ShaderType.FRAGMENT);
        if (id == null || !id.getNamespace().equals("sodium") || !id.getPath().endsWith("block_layer_opaque")) return base;
        if (format != GpuFormat.RGBA16_FLOAT && format != GpuFormat.RGBA32_FLOAT) return base;
        boolean dark = BloomSettings.onlyInTheDark();
        boolean wide = format == GpuFormat.RGBA32_FLOAT;
        return (dark ? (wide ? DARK_VARIANTS_32 : DARK_VARIANTS_16) : (wide ? VARIANTS_32 : VARIANTS_16))
                .computeIfAbsent(base, p -> new BloomTerrainPipeline(p, format, dark));
    }
}
