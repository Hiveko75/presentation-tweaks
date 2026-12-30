package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.pipeline.RenderPipeline;

/**
 * A mark draw is an extra draw. If its pipeline is not there (it did not compile, for example because a resource
 * pack's shader does not fit), the draw is left out: the item or the mob itself has already been drawn by its own
 * draw. That glow then stays off until the resources are loaded again. Every other draw passes after two type checks.
 */
public final class MarkDraws {
    private MarkDraws() {}

    public static boolean allowed(RenderPipeline pipeline) {
        if (pipeline instanceof BloomItemPipeline) return !BloomItemGlow.failure() && BloomItemPipeline.ready(pipeline);
        if (pipeline instanceof BloomCreaturePipeline) return !BloomCreatureGlow.failure() && BloomCreaturePipeline.ready(pipeline);
        return true;
    }
}
