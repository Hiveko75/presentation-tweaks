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
    /** With the "only in the dark" switch on: the mark fades by how bright the surroundings are. */
    private static final ShaderDefines MARK_DARK = ShaderDefines.builder().define("PT_BLOOM").define("PT_BLOOM_DARK").build();
    private static final Map<RenderPipeline, RenderPipeline> VARIANTS = new WeakHashMap<>();
    private static final Map<RenderPipeline, RenderPipeline> DARK_VARIANTS = new WeakHashMap<>();

    private BloomTerrainPipeline(RenderPipeline base, boolean dark) {
        super(base.getLocation().withSuffix(dark ? "_pt_bloom_dark" : "_pt_bloom"), base.getShaders(),
                base.getShaderDefines().withOverrides(dark ? MARK_DARK : MARK),
                base.getBindGroupLayouts(), base.getColorTargetStates().toArray(ColorTargetState[]::new),
                base.getDepthStencilState(), base.getPolygonMode(), base.isCull(),
                base.getVertexFormatBindings().toArray(VertexFormat[]::new), base.getPrimitiveTopology(),
                base.pushConstantSize());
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
        return BloomPass.marking() ? variant(base) : base;
    }

    /** Same cache as a marked draw. Preparation never enables marking or creates render targets. */
    public static RenderPipeline variant(RenderPipeline base) {
        if (base == null || base.getColorTargetStates().size() != 1
                || base.getColorTargetStates().getFirst().blendFunction().isPresent()
                || !base.getColorTargetStates().getFirst().writeAlpha()
                || transparency(base.getShaderDefines())) return base;
        var id = base.getShaders().get(ShaderType.FRAGMENT);
        if (id == null || !id.getNamespace().equals("sodium") || !id.getPath().endsWith("block_layer_opaque")) return base;
        boolean dark = BloomSettings.onlyInTheDark();
        return (dark ? DARK_VARIANTS : VARIANTS).computeIfAbsent(base, p -> new BloomTerrainPipeline(p, dark));
    }
}
