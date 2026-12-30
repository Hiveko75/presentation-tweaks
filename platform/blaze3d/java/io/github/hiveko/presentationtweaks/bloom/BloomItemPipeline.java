package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

/**
 * The pipeline of the item mark draw (see {@link BloomItemGlow}). Made from the game's cut-out item pipeline: the
 * same vertex stage (the game's item shader, or a resource pack's version of it), vertex format and bindings, so
 * a face lands where the item's own draw put it. Its own: the fragment stage ({@code core/bloom_item_mark}), which
 * writes only the mark; a colour mask that lets only the alpha through; no blending; the depth test of the
 * original, but no depth write.
 */
public final class BloomItemPipeline extends PipelineCopy {
    private static final Identifier MARK_SHADER = Identifier.fromNamespaceAndPath("presentation-tweaks", "core/bloom_item_mark");
    public static final int ATLASES = 2;

    BloomItemPipeline(RenderPipeline base, int variant, WorldFormat format) {
        super(base, PipelineChange.mark(base, "_pt_bloom_mark_" + variant, MARK_SHADER, MarkShaders.item(variant), format, base.isCull()));
    }

    /**
     * Whether the mark pipeline can be drawn with right now, asked before each of its draws. The device keeps the
     * compiled pipeline, so only the first question costs anything. If it did not compile, the mark draws stop
     * until the resources are loaded again.
     */
    public static boolean ready(RenderPipeline pipeline) {
        return MarkSetup.ready(pipeline, "item", BloomItemGlow::failed);
    }

    public static int atlas(RenderType type) {
        return MarkTypes.atlas(type);
    }

    public static RenderType type(int atlas, int variant) {
        WorldFormat format = BloomPass.format();
        return format == null ? null : MarkTypes.item(atlas, variant, format);
    }
}
