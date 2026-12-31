package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.commands.RenderPass;
import io.github.hiveko.presentationtweaks.bloom.SeeThroughMarks;
import net.minecraft.client.renderer.LevelRenderer;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Bloom: the last step of Improved Transparency, where the marks of see-through things are drawn. The method draws a
 * full-screen triangle three times: the depth bounds, their cull, and this step. The step is known by its pipeline,
 * not by counting: the draw that follows once the game has asked for {@code OIT_COMPOSITE}. (A slice from there would
 * begin at the top of the method if that field were ever missing, and take the first draw.) Optional: without either
 * hook see-through things do not glow in that mode, and nothing else changes.
 */
@Mixin(LevelRenderer.class)
public abstract class BloomCompositeMixin {
    @ModifyExpressionValue(method = "executeOit", require = 0, at = @At(value = "FIELD", opcode = Opcodes.GETSTATIC,
            target = "Lnet/minecraft/client/renderer/pipeline/RenderPipelines;OIT_COMPOSITE:Lcom/mojang/blaze3d/pipeline/RenderPipeline;"))
    private RenderPipeline pt$lastStep(RenderPipeline pipeline, @Share("lastStep") LocalBooleanRef lastStep) {
        lastStep.set(true);
        return pipeline;
    }

    @WrapOperation(method = "executeOit", require = 0, at = @At(value = "INVOKE",
            target = "Lcom/mojang/renderpearl/api/commands/RenderPass;draw(IIII)V"))
    private void pt$marks(RenderPass pass, int count, int instances, int first, int instance, Operation<Void> original,
            @Share("lastStep") LocalBooleanRef lastStep) {
        if (!lastStep.get()) {
            original.call(pass, count, instances, first, instance);
            return;
        }
        lastStep.set(false);
        SeeThroughMarks.composite(pass, () -> original.call(pass, count, instances, first, instance));
    }
}
