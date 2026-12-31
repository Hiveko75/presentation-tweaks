package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.commands.RenderPass;
import io.github.hiveko.presentationtweaks.bloom.SeeThroughMarks;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Bloom: the last step of Improved Transparency, where the marks of see-through things are drawn. The method draws a
 * full-screen triangle three times: the depth bounds, their cull, and this step. Optional: without this hook
 * see-through things do not glow in that mode, and nothing else changes.
 */
@Mixin(LevelRenderer.class)
public abstract class BloomCompositeMixin {
    @WrapOperation(method = "executeOit", require = 0, at = @At(value = "INVOKE", ordinal = 2,
            target = "Lcom/mojang/renderpearl/api/commands/RenderPass;draw(IIII)V"))
    private void pt$marks(RenderPass pass, int count, int instances, int first, int instance, Operation<Void> original) {
        SeeThroughMarks.composite(pass, () -> original.call(pass, count, instances, first, instance));
    }
}
