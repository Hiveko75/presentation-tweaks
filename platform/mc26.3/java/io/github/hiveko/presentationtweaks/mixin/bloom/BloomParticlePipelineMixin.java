package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import io.github.hiveko.presentationtweaks.bloom.BloomParticleLayer;
import io.github.hiveko.presentationtweaks.bloom.BloomParticlePipeline;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.RenderPipelines;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Bloom: where a particle layer is asked for its pipeline. The game's draw asks here, and so does AsyncParticles
 * for every draw. The solid layers share one pipeline; in a frame the bloom marks they get its marking variant
 * (only tagged particles are marked). The glow layer gets its own variant.
 */
@Mixin(SingleQuadParticle.Layer.class)
public abstract class BloomParticlePipelineMixin {
    @ModifyReturnValue(method = "pipeline", at = @At("RETURN"))
    private RenderPipeline pt$mark(RenderPipeline original) {
        if (original == RenderPipelines.OPAQUE_PARTICLE) return BloomParticlePipeline.select(original, false);
        if ((Object) this == BloomParticleLayer.GLOW) return BloomParticlePipeline.select(original, true);
        return original;
    }
}
