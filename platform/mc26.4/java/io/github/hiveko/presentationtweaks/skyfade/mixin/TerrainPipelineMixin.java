package io.github.hiveko.presentationtweaks.skyfade.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import io.github.hiveko.presentationtweaks.skyfade.TerrainFadePipeline;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Choose at draw time so switching Voxy or Iris never requires an extra resource reload. */
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.ShaderChunkRenderer", remap = false)
public abstract class TerrainPipelineMixin {
    @ModifyExpressionValue(method = "begin", require = 0, remap = false, at = @At(value = "INVOKE",
            target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/shader/SodiumTerrainPipelines;compileProgram("
                    + "Lnet/caffeinemc/mods/sodium/client/render/chunk/shader/ShaderCompilationParameters;)"
                    + "Lcom/mojang/blaze3d/pipeline/RenderPipeline;"))
    private RenderPipeline skyFade$selectPipeline(RenderPipeline original) {
        return TerrainFadePipeline.select(original);
    }
}
