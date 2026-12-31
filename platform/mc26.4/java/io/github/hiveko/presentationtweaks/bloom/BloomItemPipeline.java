package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import java.util.Optional;
import net.minecraft.client.renderer.ShaderDefines;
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
    private static final ShaderDefines GLINT = ShaderDefines.builder().define("PT_BLOOM_GLINT").build();
    public static final int ATLASES = 2;
    /** Without and with the enchantment glint. */
    private final BloomItemPipeline[] seeThrough = new BloomItemPipeline[2];

    private BloomItemPipeline(RenderPipeline base, int variant) {
        super(base.getLocation().withSuffix("_pt_bloom_mark_" + variant), MarkShaders.shaders(base.getShaders(), MARK_SHADER),
                base.getShaderDefines().withOverrides(MarkShaders.item(variant)), base.getBindGroupLayouts(),
                new ColorTargetState[]{new ColorTargetState(Optional.empty(), ColorTargetState.WRITE_ALPHA)},
                new DepthStencilState(base.getDepthStencilState().depthTest(), false), base.getPolygonMode(), base.isCull(),
                base.getVertexFormatBindings().toArray(VertexFormat[]::new), base.getPrimitiveTopology(),
                base.pushConstantSize());
    }

    /** The same mark for the last step of Improved Transparency, where the stronger of two marks stays. */
    private BloomItemPipeline(BloomItemPipeline mark, boolean glint) {
        super(mark.getLocation().withSuffix(glint ? "_oit_glint" : "_oit"), mark.getShaders(),
                SeeThroughMarks.defines(glint ? mark.getShaderDefines().withOverrides(GLINT) : mark.getShaderDefines()),
                MarkSetup.bindings(mark), new ColorTargetState[]{MarkSetup.STRONGEST},
                mark.getDepthStencilState(), mark.getPolygonMode(), mark.isCull(),
                mark.getVertexFormatBindings().toArray(VertexFormat[]::new), mark.getPrimitiveTopology(),
                mark.pushConstantSize());
    }

    /** Made when the first see-through item asks for it. Render thread only. */
    BloomItemPipeline seeThrough(boolean glint) {
        int slot = glint ? 1 : 0;
        if (seeThrough[slot] == null) seeThrough[slot] = new BloomItemPipeline(this, glint);
        return seeThrough[slot];
    }

    /**
     * Whether the mark pipeline can be drawn with right now, asked before each of its draws with the same key the
     * draw itself looks up. A pipeline that did not compile answers null here (the draw's own lookup would throw);
     * the mark draws then stop until the resources are loaded again.
     */
    public static boolean ready(RenderPipeline pipeline, RenderPassLayout.Subpass subpass) {
        return MarkSetup.ready(pipeline, subpass, "item", BloomItemGlow::failed);
    }

    static BloomItemPipeline create(RenderPipeline base, int variant, GpuFormat format) {
        return new BloomItemPipeline(base, variant);
    }

    public static int atlas(RenderType type) {
        return MarkShaders.atlas(type);
    }

    public static RenderType type(int atlas, int variant) {
        return MarkTypes.item(atlas, variant, null);
    }
}
