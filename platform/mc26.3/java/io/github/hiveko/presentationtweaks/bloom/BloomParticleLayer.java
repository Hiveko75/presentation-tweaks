package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.TextureAtlas;

/**
 * The glow layer: the see-through particles that glow. Where the layer is asked for its pipeline
 * ({@code BloomParticlePipelineMixin}) it gives the marking variant in a frame the bloom marks, and the game's own
 * see-through pipeline in any other frame. With Improved Transparency it names the game's own pipeline set.
 */
public final class BloomParticleLayer {
    /**
     * What makes the glow layer a different layer. A layer is a record and the game keeps layers in a hash map, so
     * one with the game's own four values would be the game's see-through layer. This pipeline object is a plain
     * copy of the game's see-through pipeline under another name. It is only a key: it is never handed out, compiled
     * or drawn ({@code BloomParticlePipelineMixin} answers for it).
     */
    public static final RenderPipeline KEY = BloomParticlePipeline.key(RenderPipelines.TRANSLUCENT_PARTICLE);
    public static final SingleQuadParticle.Layer GLOW = new SingleQuadParticle.Layer(true, TextureAtlas.LOCATION_PARTICLES,
            KEY, RenderPipelines.OIT_PARTICLE);

    private BloomParticleLayer() {}

    public static SingleQuadParticle.Layer select(SingleQuadParticle.Layer original, Object particle) {
        // By the particle's kind and the last drawn frame, never by this frame's own flag: the game asks before the
        // frame is drawn, and AsyncParticles asks on its own threads. Whether the marking pipeline is used is
        // decided at the draw.
        return original == SingleQuadParticle.Layer.TRANSLUCENT && BloomParticles.expected() && BloomParticles.glowKind(particle)
                ? GLOW : original;
    }
}
