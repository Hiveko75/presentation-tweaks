package io.github.hiveko.presentationtweaks.bloom;

import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.TextureAtlas;

/**
 * The glow layer: the see-through particles that glow. It names the game's own see-through pipelines; the marking
 * variant is swapped in where the layer is asked for its pipeline ({@code BloomParticlePipelineMixin}), only in a
 * frame the bloom marks. In any other frame, and with Improved Transparency, it draws exactly as the game's layer.
 */
public final class BloomParticleLayer {
    public static final SingleQuadParticle.Layer GLOW = new SingleQuadParticle.Layer(true, TextureAtlas.LOCATION_PARTICLES,
            RenderPipelines.TRANSLUCENT_PARTICLE, RenderPipelines.OIT_PARTICLE);

    private BloomParticleLayer() {}

    public static SingleQuadParticle.Layer select(SingleQuadParticle.Layer original, Object particle) {
        return original == SingleQuadParticle.Layer.TRANSLUCENT && BloomParticles.on() && BloomParticles.glowKind(particle)
                ? GLOW : original;
    }
}
