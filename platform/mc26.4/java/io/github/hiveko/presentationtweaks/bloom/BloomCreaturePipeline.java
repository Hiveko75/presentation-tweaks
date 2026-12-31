package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import io.github.hiveko.presentationtweaks.bloom.MarkShaders.Rules;
import java.util.Optional;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

/**
 * The pipeline of the creature mark draw (see {@link BloomCreatureGlow}). Made from the game's cut-out creature
 * pipeline: the same vertex stage (the game's creature shader, or a resource pack's version of it), vertex format
 * and bindings, so a part lands where the creature's own draw put it. Its own: the fragment stage
 * ({@code core/bloom_creature_mark}), which writes only the mark; a colour mask that lets only the alpha through;
 * no blending; the depth test of the original, but no depth write. Which faces are left out and below which texture
 * alpha nothing is drawn follow the glowing layer's own pipeline (the eyes layer leaves out back faces, the other
 * emissive layer does not; the eyes layer has an alpha limit on 26.4 and none on 26.3), so the mark covers what
 * the layer covers. For a resource pack's texture the other mod's usual draw is taken: both sides, limit 0.1.
 * One pipeline for each set of these rules that comes up, without and with "only in the dark", and one draw type per
 * glow texture for each.
 */
public final class BloomCreaturePipeline extends RenderPipeline {
    private static final Identifier MARK_SHADER = Identifier.fromNamespaceAndPath("presentation-tweaks", "core/bloom_creature_mark");
    private BloomCreaturePipeline seeThrough;

    BloomCreaturePipeline(RenderPipeline base, Rules rules) {
        super(base.getLocation().withSuffix(rules.suffix()), MarkShaders.shaders(base.getShaders(), MARK_SHADER),
                base.getShaderDefines().withOverrides(MarkShaders.creature(rules)), base.getBindGroupLayouts(),
                new ColorTargetState[]{new ColorTargetState(Optional.empty(), ColorTargetState.WRITE_ALPHA)},
                new DepthStencilState(base.getDepthStencilState().depthTest(), false), base.getPolygonMode(), rules.cull(),
                base.getVertexFormatBindings().toArray(VertexFormat[]::new), base.getPrimitiveTopology(),
                base.pushConstantSize());
    }

    /** The same mark for the last step of Improved Transparency, where the stronger of two marks stays. */
    private BloomCreaturePipeline(BloomCreaturePipeline mark) {
        super(mark.getLocation().withSuffix("_oit"), mark.getShaders(), SeeThroughMarks.defines(mark.getShaderDefines()),
                MarkSetup.bindings(mark), new ColorTargetState[]{MarkSetup.STRONGEST},
                mark.getDepthStencilState(), mark.getPolygonMode(), mark.isCull(),
                mark.getVertexFormatBindings().toArray(VertexFormat[]::new), mark.getPrimitiveTopology(),
                mark.pushConstantSize());
        // This is already the composite variant. Asking again must not add another set of bindings.
        this.seeThrough = this;
    }

    /** Made when the first glowing layer asks for it. Render thread only. */
    BloomCreaturePipeline seeThrough() {
        if (seeThrough == null) seeThrough = new BloomCreaturePipeline(this);
        return seeThrough;
    }

    /**
     * Whether the mark pipeline can be drawn with right now, asked before each of its draws with the same key the
     * draw itself looks up. A pipeline that did not compile answers null here (the draw's own lookup would throw);
     * the mark draws then stop until the resources are loaded again.
     */
    public static boolean ready(RenderPipeline pipeline, RenderPassLayout.Subpass subpass) {
        return MarkSetup.ready(pipeline, subpass, "creature", BloomCreatureGlow::failed);
    }

    public static void reset() {
        MarkTypes.resetCreatures();
    }

    public static RenderType type(Identifier texture, boolean dark, RenderType source) {
        return MarkTypes.creature(texture, dark, source, null);
    }
}
