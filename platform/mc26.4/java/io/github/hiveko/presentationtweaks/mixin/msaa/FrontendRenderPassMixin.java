package io.github.hiveko.presentationtweaks.mixin.msaa;

import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import com.mojang.renderpearl.frontend.FrontendRenderPass;
import io.github.hiveko.presentationtweaks.msaa.MsaaPipelines;
import io.github.hiveko.presentationtweaks.msaa.PassSamples;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * In a multisampled pass every pipeline the game sets is swapped for its copy built for that sample count. Only
 * Vulkan textures ever report more than one sample, so on OpenGL this never does anything.
 */
@Mixin(FrontendRenderPass.class)
public abstract class FrontendRenderPassMixin implements PassSamples {
    @Unique private int presentationTweaks$samples = 1;

    @Shadow public abstract RenderPassLayout.Subpass activeSubpass();

    @Override
    public void presentationTweaks$setSamples(int samples) {
        presentationTweaks$samples = samples;
    }

    @ModifyVariable(method = "setPipeline", at = @At("HEAD"), argsOnly = true)
    private CompiledRenderPipeline presentationTweaks$pipelineForSamples(CompiledRenderPipeline pipeline) {
        int samples = presentationTweaks$samples;
        return samples <= 1 ? pipeline : MsaaPipelines.forSamples(pipeline, samples, activeSubpass());
    }
}
