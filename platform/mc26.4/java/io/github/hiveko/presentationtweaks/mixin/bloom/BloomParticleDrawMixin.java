package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import io.github.hiveko.presentationtweaks.bloom.BloomParticlePipeline;
import io.github.hiveko.presentationtweaks.bloom.BloomParticles;
import net.minecraft.client.renderer.feature.QuadParticleFeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Bloom: the game's own particle draw. If the marking pipeline cannot be compiled for the pass that is really
 * drawn, that layer is drawn with the game's pipeline, and the particle glow stays off until the resources are
 * loaded again. Every other pipeline passes untouched. AsyncParticles' GPU way draws a copy of the pipeline with
 * its own call and does not come through here. Optional: without this hook the draw is as the game's.
 */
@Mixin(QuadParticleFeatureRenderer.class)
public abstract class BloomParticleDrawMixin {
    @WrapOperation(method = "drawLayers", require = 0, at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/systems/RenderSystem;getCompiledPipeline(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lcom/mojang/renderpearl/api/pipeline/RenderPassLayout$Subpass;)Lcom/mojang/renderpearl/api/pipeline/CompiledRenderPipeline;"))
    private static CompiledRenderPipeline pt$guard(RenderPipeline pipeline, RenderPassLayout.Subpass subpass, Operation<CompiledRenderPipeline> original) {
        if (pipeline instanceof BloomParticlePipeline glow) {
            try {
                return original.call(pipeline, subpass);
            } catch (RuntimeException failure) {
                BloomParticles.failed(failure);
                return original.call(glow.base(), subpass);
            }
        }
        return original.call(pipeline, subpass);
    }
}
