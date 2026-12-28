package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.commands.RenderPass;
import io.github.hiveko.presentationtweaks.bloom.BloomItemGlow;
import io.github.hiveko.presentationtweaks.bloom.BloomItemPipeline;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Bloom: the item mark draw is an extra draw, so if it fails (the pipeline cannot be compiled or bound, for example
 * because a resource pack's item shader does not fit) it is simply left out: the item itself has already been drawn
 * by its own draw. The item glow then stays off until the resources are loaded again. Every other draw passes
 * through untouched after one type check.
 */
@Mixin(PreparedRenderType.class)
public abstract class BloomItemDrawMixin {
    @WrapMethod(method = "draw")
    private void pt$guard(StagedVertexBuffer.ExecuteInfo info, RenderPass pass, RenderPipeline pipeline, Operation<Void> original) {
        if (pipeline instanceof BloomItemPipeline) {
            if (BloomItemGlow.failure()) return;
            try {
                original.call(info, pass, pipeline);
            } catch (RuntimeException failure) {
                BloomItemGlow.failed(failure);
            }
            return;
        }
        original.call(info, pass, pipeline);
    }
}
