package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.renderer.ShaderDefines;

/** One variant per original terrain pipeline of Sodium: the same but for the defines that switch on the bloom's mark. */
public final class BloomTerrainPipeline extends PipelineCopy {
    private static final ShaderDefines MARK = ShaderDefines.builder().define("PT_BLOOM").build();
    /** With the "only in the dark" switch on: the mark fades by how bright the surroundings are. */
    private static final ShaderDefines MARK_DARK = ShaderDefines.builder().define("PT_BLOOM").define("PT_BLOOM_DARK").build();
    private record Kind(WorldFormat format, boolean dark) {}
    private static final Map<Kind, Map<RenderPipeline, RenderPipeline>> VARIANTS = new HashMap<>();

    private BloomTerrainPipeline(RenderPipeline base, Kind kind) {
        super(base, PipelineChange.draw(base, kind.dark() ? "_pt_bloom_dark" : "_pt_bloom", null,
                kind.dark() ? MARK_DARK : MARK, kind.format(), PipelineCopy.blend(base)));
    }

    /**
     * The pipeline to draw a terrain layer with. In a frame the bloom marks: the marking variant of an opaque layer.
     * Making or compiling it can fail (a resource pack's own shader); then the original is used and bloom goes off.
     */
    public static RenderPipeline select(RenderPipeline base) {
        if (!BloomPass.marking()) return base;
        try {
            RenderPipeline variant = variant(base, BloomPass.format());
            if (variant == base || MarkSetup.compiles(variant)) return variant;
            BloomPass.terrainFailed(new IllegalStateException("The bloom's terrain pipeline did not compile: " + variant.getLocation()));
        } catch (RuntimeException failure) {
            BloomPass.terrainFailed(failure);
        }
        return base;
    }

    static RenderPipeline variant(RenderPipeline base, WorldFormat format) {
        if (base == null || format == null || !PipelineCopy.writesAlpha(base) || PipelineCopy.blend(base).isPresent()) return base;
        var shader = base.getFragmentShader();
        if (!shader.getNamespace().equals("sodium") || !shader.getPath().endsWith("block_layer_opaque")) return base;
        Kind kind = new Kind(format, BloomDark.test());
        return VARIANTS.computeIfAbsent(kind, made -> new WeakHashMap<>()).computeIfAbsent(base, p -> new BloomTerrainPipeline(p, kind));
    }
}
