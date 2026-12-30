package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import io.github.hiveko.presentationtweaks.bloom.MarkShaders.Rules;
import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

/**
 * The pipeline of the creature mark draw (see {@link BloomCreatureGlow}). Made from the game's cut-out creature
 * pipeline: the same vertex stage, vertex format and bindings, so a part lands where the creature's own draw put it.
 * Its own: the fragment stage ({@code core/bloom_creature_mark}), which writes only the mark; a colour mask that
 * lets only the alpha through; no blending; the depth test of the original, but no depth write. Which faces are left
 * out and below which texture alpha nothing is drawn follow the glowing layer's own pipeline, so the mark covers
 * what the layer covers. For a resource pack's texture the other mod's usual draw is taken: both sides, limit 0.1.
 */
public final class BloomCreaturePipeline extends PipelineCopy {
    private static final Identifier MARK_SHADER = Identifier.fromNamespaceAndPath("presentation-tweaks", "core/bloom_creature_mark");

    BloomCreaturePipeline(RenderPipeline base, Rules rules) {
        super(base, PipelineChange.mark(base, rules.suffix(), MARK_SHADER, MarkShaders.creature(rules), rules.format(), rules.cull()));
    }

    /** As {@link BloomItemPipeline#ready}, for the mobs' mark draw. */
    public static boolean ready(RenderPipeline pipeline) {
        return MarkSetup.ready(pipeline, "creature", BloomCreatureGlow::failed);
    }

    public static void reset() {
        MarkTypes.resetCreatures();
    }

    public static RenderType type(Identifier texture, boolean dark, RenderType source) {
        WorldFormat format = BloomPass.format();
        return format == null ? null : MarkTypes.creature(texture, dark, source, format);
    }
}
