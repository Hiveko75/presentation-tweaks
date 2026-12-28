package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import io.github.hiveko.presentationtweaks.bloom.BloomParticlePipeline;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.pipeline.variant.ParticleRenderPipelineVariant;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Bloom: where the game hands out a particle pipeline. The layers ask here at every draw, and so does
 * AsyncParticles. The solid variant, without Improved Transparency, gets its marking variant in a frame the bloom
 * marks (only tagged particles are marked). The glow layer asks for its own ({@code BloomParticleLayer}).
 */
@Mixin(RenderPipelines.class)
public abstract class BloomParticlePipelineMixin {
    @ModifyReturnValue(method = "particle", at = @At("RETURN"))
    private static RenderPipeline pt$mark(RenderPipeline original, @Local(argsOnly = true) RenderPipelines.ParticleParameters parameters) {
        if (parameters.oitStage() == null && parameters.variant() == ParticleRenderPipelineVariant.OPAQUE) {
            return BloomParticlePipeline.select(original, false);
        }
        return original;
    }
}
