package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import io.github.hiveko.presentationtweaks.bloom.BloomTerrainPipeline;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Bloom: Sodium asks for a terrain layer's pipeline right before it draws the layer; a marked frame gets the marking one.
 * The method is named without its parameters: Sodium 0.9.4 gave it a second one, for its spherical fog setting.
 */
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.ShaderChunkRenderer", remap = false)
public abstract class BloomTerrainPipelineMixin {
    @ModifyExpressionValue(method = "begin", require = 1, remap = false, at = @At(value = "INVOKE",
            target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/ShaderChunkRenderer;compileProgram"))
    private RenderPipeline pt$select(RenderPipeline base) {
        return BloomTerrainPipeline.select(base);
    }
}
