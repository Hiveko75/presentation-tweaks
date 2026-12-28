package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import io.github.hiveko.presentationtweaks.bloom.BloomItemGlow;
import io.github.hiveko.presentationtweaks.bloom.BloomItemPipeline;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Bloom: if the marking item pipeline cannot be compiled, the items of that draw are drawn with the game's own
 * pipeline, and the item glow stays off until the shaders are loaded again. Every other pipeline passes untouched.
 */
@Mixin(PreparedRenderType.class)
public abstract class BloomItemDrawMixin {
    @WrapOperation(method = "draw", require = 1, at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/systems/RenderSystem;getCompiledPipeline(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lcom/mojang/renderpearl/api/pipeline/RenderPassLayout$Subpass;)Lcom/mojang/renderpearl/api/pipeline/CompiledRenderPipeline;"))
    private CompiledRenderPipeline pt$guard(RenderPipeline pipeline, RenderPassLayout.Subpass subpass, Operation<CompiledRenderPipeline> original) {
        if (pipeline instanceof BloomItemPipeline glow) {
            try {
                return original.call(pipeline, subpass);
            } catch (RuntimeException failure) {
                BloomItemGlow.failed(failure);
                return original.call(glow.base(), subpass);
            }
        }
        return original.call(pipeline, subpass);
    }
}
