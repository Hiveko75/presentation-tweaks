package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import io.github.hiveko.presentationtweaks.bloom.BloomSkyPipeline;
import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import net.minecraft.client.renderer.SkyRenderer;
import org.spongepowered.asm.mixin.Mixin;
import io.github.hiveko.presentationtweaks.bloom.CelestialMark;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Bloom: the sun and the moon. The game draws both, and the End's flash, through one method. Only the draw that
 * {@code renderSun} or {@code renderMoon} starts gets the marking pipeline; the flash keeps the game's.
 */
@Mixin(SkyRenderer.class)
public abstract class BloomSkyMixin {
    @WrapOperation(method = "drawCelestialBody", require = 1, at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/systems/RenderSystem;getCompiledPipeline(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lcom/mojang/renderpearl/api/pipeline/RenderPassLayout$Subpass;)Lcom/mojang/renderpearl/api/pipeline/CompiledRenderPipeline;"))
    private CompiledRenderPipeline pt$mark(RenderPipeline base, RenderPassLayout.Subpass subpass, Operation<CompiledRenderPipeline> original) {
        CelestialMark body = CelestialMark.take();
        if (body != CelestialMark.NONE) {
            // Choosing the variant builds it on first use, and compiling it can fail: both inside the guarded part.
            try {
                RenderPipeline variant = BloomSkyPipeline.select(base, subpass, body == CelestialMark.SUN);
                if (variant != base) return original.call(variant, subpass);
            } catch (RuntimeException failure) {
                BloomPass.skyFailed(failure);
            }
        }
        return original.call(base, subpass);
    }
}
