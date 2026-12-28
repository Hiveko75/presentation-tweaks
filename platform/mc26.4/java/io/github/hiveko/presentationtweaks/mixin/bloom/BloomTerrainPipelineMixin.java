package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import io.github.hiveko.presentationtweaks.bloom.BloomTerrainPipeline;
import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Select and compile at the actual draw; a failed bloom pipeline falls back to the original. */
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.DefaultChunkRenderer", remap = false)
public abstract class BloomTerrainPipelineMixin {
    @WrapOperation(method = "render", require = 1, remap = false, at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/systems/RenderSystem;getCompiledPipeline(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lcom/mojang/renderpearl/api/pipeline/RenderPassLayout$Subpass;)Lcom/mojang/renderpearl/api/pipeline/CompiledRenderPipeline;"))
    private CompiledRenderPipeline pt$compile(RenderPipeline base, RenderPassLayout.Subpass subpass, Operation<CompiledRenderPipeline> original) {
        // Choosing the variant builds it on first use, so that is inside the guarded part too.
        try {
            RenderPipeline variant = BloomTerrainPipeline.select(base);
            if (variant != base) return original.call(variant, subpass);
        } catch (RuntimeException failure) {
            BloomPass.terrainFailed(failure);
        }
        return original.call(base, subpass);
    }
}
