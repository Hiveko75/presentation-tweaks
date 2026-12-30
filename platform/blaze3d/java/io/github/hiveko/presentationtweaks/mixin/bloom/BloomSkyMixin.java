package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import io.github.hiveko.presentationtweaks.bloom.BloomSkyPipeline;
import io.github.hiveko.presentationtweaks.bloom.CelestialMark;
import net.minecraft.client.renderer.SkyRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Bloom: the sun and the moon. On these versions each has a draw of its own; the End's flash is not touched. */
@Mixin(SkyRenderer.class)
public abstract class BloomSkyMixin {
    private static final String CELESTIAL = "Lnet/minecraft/client/renderer/RenderPipelines;CELESTIAL:Lcom/mojang/blaze3d/pipeline/RenderPipeline;";

    @ModifyExpressionValue(method = "renderSun", at = @At(value = "FIELD", target = CELESTIAL))
    private RenderPipeline pt$sun(RenderPipeline original) {
        return BloomSkyPipeline.select(original, CelestialMark.SUN);
    }

    @ModifyExpressionValue(method = "renderMoon", at = @At(value = "FIELD", target = CELESTIAL))
    private RenderPipeline pt$moon(RenderPipeline original) {
        return BloomSkyPipeline.select(original, CelestialMark.MOON);
    }
}
