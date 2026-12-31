package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.pipeline.variant.ParticleRenderPipelineVariant;
import net.minecraft.client.renderer.texture.TextureAtlas;

/**
 * The glow layer: the see-through particles that glow. Asked for its pipeline at every draw: the marking variant in
 * a frame the bloom marks, otherwise the game's own see-through pipeline. With Improved Transparency (a stage is given
 * then) the game's as well, and their marks follow in the last step ({@link SeeThroughMarks}).
 */
public final class BloomParticleLayer {
    public static final SingleQuadParticle.Layer GLOW = new SingleQuadParticle.Layer(true, TextureAtlas.LOCATION_PARTICLES,
            BloomParticleLayer::pipeline);

    private BloomParticleLayer() {}

    private static RenderPipeline pipeline(OitStage stage) {
        RenderPipeline base = RenderPipelines.particle(new RenderPipelines.ParticleParameters(ParticleRenderPipelineVariant.TRANSLUCENT, stage));
        return stage == null ? BloomParticlePipeline.select(base, true) : SeeThroughMarks.glowLayer(base, stage);
    }

    public static SingleQuadParticle.Layer select(SingleQuadParticle.Layer original, Object particle) {
        // By the particle's kind and the last drawn frame, never by this frame's own flag: the game asks before the
        // frame is drawn, and AsyncParticles asks on its own threads. Whether the marking pipeline is used is
        // decided at the draw.
        return original == SingleQuadParticle.Layer.TRANSLUCENT && BloomParticles.expected() && BloomParticles.glowKind(particle)
                ? GLOW : original;
    }
}
