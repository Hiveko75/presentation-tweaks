package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import java.util.Optional;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

/**
 * The pipeline of the item mark draw (see {@link BloomItemGlow}). Made from the game's cut-out item pipeline: the
 * same vertex stage (the game's item shader, or a resource pack's version of it), vertex format and bindings, so
 * a face lands where the item's own draw put it. Its own: the fragment stage ({@code core/bloom_item_mark}), which
 * writes only the mark; a colour mask that lets only the alpha through; no blending; the depth test of the
 * original, but no depth write.
 */
public final class BloomItemPipeline extends RenderPipeline {
    private static final Identifier MARK_SHADER = Identifier.fromNamespaceAndPath("presentation-tweaks", "core/bloom_item_mark");
    public static final int ATLASES = 2;

    private BloomItemPipeline(RenderPipeline base, int variant, GpuFormat format) {
        super(base.getLocation().withSuffix("_pt_bloom_mark_" + variant + "_" + format.name().toLowerCase(java.util.Locale.ROOT)),
                MarkShaders.shaders(base.getShaders(), MARK_SHADER), base.getShaderDefines().withOverrides(MarkShaders.item(variant)), base.getBindGroupLayouts(),
                new ColorTargetState[]{new ColorTargetState(Optional.empty(), format, ColorTargetState.WRITE_ALPHA)},
                new DepthStencilState(base.getDepthStencilState().depthTest(), false), base.getPolygonMode(), base.isCull(),
                base.getVertexFormatBindings().toArray(VertexFormat[]::new), base.getPrimitiveTopology(),
                base.pushConstantSize(), base.getSortKey());
    }

    /**
     * Whether the mark pipeline can be drawn with right now, asked before each of its draws with the same key the
     * draw itself looks up. A pipeline that did not compile answers null here (the draw's own lookup would throw);
     * the mark draws then stop until the resources are loaded again.
     */
    public static boolean ready(RenderPipeline pipeline) {
        return MarkSetup.ready(pipeline, "item", BloomItemGlow::failed);
    }

    static BloomItemPipeline create(RenderPipeline base, int variant, GpuFormat format) {
        return new BloomItemPipeline(base, variant, format);
    }

    public static int atlas(RenderType type) {
        return MarkShaders.atlas(type);
    }

    public static RenderType type(int atlas, int variant) {
        GpuFormat format = BloomPass.format();
        if (format != GpuFormat.RGBA16_FLOAT && format != GpuFormat.RGBA32_FLOAT) return null;
        return MarkTypes.item(atlas, variant, format);
    }
}
