package io.github.hiveko.presentationtweaks.mixin.msaa;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import io.github.hiveko.presentationtweaks.msaa.MsaaPipelines;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Remembers which pipeline description each compiled pipeline came from, so a copy can be built from it. */
@Mixin(targets = "com.mojang.blaze3d.pipeline.PipelineBuilder")
public abstract class PipelineBuilderMixin {
    @Inject(method = "compilePipeline(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lcom/mojang/renderpearl/api/pipeline/RenderPassLayout$Subpass;Lcom/mojang/blaze3d/pipeline/ShaderSource;)Lcom/mojang/renderpearl/api/pipeline/CompiledRenderPipeline$Pending;",
            at = @At("RETURN"), cancellable = true)
    private void presentationTweaks$remember(RenderPipeline pipeline, RenderPassLayout.Subpass subpass,
            ShaderSource shaderSource, CallbackInfoReturnable<CompiledRenderPipeline.Pending> cir) {
        CompiledRenderPipeline.Pending pending = cir.getReturnValue();
        if (pending == null) return;
        cir.setReturnValue(() -> MsaaPipelines.remember(pipeline, pending.finishCompile()));
    }
}
