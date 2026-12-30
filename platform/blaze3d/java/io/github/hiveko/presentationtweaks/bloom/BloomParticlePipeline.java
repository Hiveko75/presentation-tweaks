package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import java.util.Optional;

/**
 * A particle pipeline of the game with shader defines that switch on the bloom's mark in {@code core/particle}
 * (added behind those defines by {@link BloomShaderSource}). Two kinds: the solid layer's, otherwise unchanged,
 * and the glow layer's, the see-through pipeline with a blend that adds colour and alpha. See {@link BloomParticles}.
 */
public final class BloomParticlePipeline extends PipelineCopy {
    private static final ParticleVariants<RenderPipeline> VARIANTS = new ParticleVariants<>(2);
    private final RenderPipeline base;

    private BloomParticlePipeline(RenderPipeline base, PipelineChange change) {
        super(base, change);
        this.base = base;
    }

    private static BloomParticlePipeline mark(RenderPipeline base, boolean glow, boolean dark, WorldFormat format) {
        // the glow layer: colour added to the picture, and the mark added to the alpha that is there
        return new BloomParticlePipeline(base, PipelineChange.draw(base, (glow ? "_pt_bloom_glow" : "_pt_bloom") + (dark ? "_dark" : ""), null,
                MarkShaders.particle(glow, dark), format, glow ? Optional.of(BlendFunction.ADDITIVE) : PipelineCopy.blend(base)));
    }

    /** A copy of a pipeline that differs only in its name. Used as a key, never drawn (see BloomParticleLayer). */
    static RenderPipeline key(RenderPipeline base) {
        return new BloomParticlePipeline(base, PipelineChange.name(base, "_pt_bloom_glow_key"));
    }

    /** The game's pipeline this one was made from. */
    public RenderPipeline base() { return base; }

    /**
     * The resources were loaded again. The variants themselves stay: a pipeline here only describes shaders, defines
     * and blending, the device compiles it anew, and AsyncParticles keeps every pipeline it was once given, so
     * making new ones at each reload would pile them up there. Only the test of each variant is done again.
     */
    public static void reloaded() {
        VARIANTS.reloaded();
    }

    /**
     * The pipeline to draw a particle layer with: the marking variant in a frame the bloom marks, otherwise the one
     * given. {@code glow}: the variant of the glow layer (given the game's see-through pipeline).
     */
    public static RenderPipeline select(RenderPipeline base, boolean glow) {
        return ParticleVariants.guard(base, dark -> {
            WorldFormat format = BloomPass.format();
            if (format == null) return base;
            return VARIANTS.select(base, glow, dark, format.index(),
                    () -> MarkShaders.acceptsParticle(base, glow) ? mark(base, glow, dark, format) : null,
                    BloomParticlePipeline::compile);
        });
    }

    private static void compile(RenderPipeline variant) {
        if (!MarkSetup.compiles(variant)) {
            throw new IllegalStateException("The bloom's particle pipeline did not compile: " + variant.getLocation());
        }
    }
}
