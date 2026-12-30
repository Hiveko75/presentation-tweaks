package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.hiveko.presentationtweaks.bloom.MarkQueue;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Bloom: the places where the game draws everything that waits in a buffer source, in the world's main pass and for
 * the hand. The marks of items and mobs come right after ({@link MarkQueue}). The main pass is a lambda, which has
 * another name in each of the two versions.
 */
@Mixin({LevelRenderer.class, GameRenderer.class, ItemInHandRenderer.class})
public abstract class BloomMarkQueueMixin {
    @WrapOperation(method = {"lambda$addMainPass$0", "method_62214", "renderLevel", "renderItemInHand", "renderHandsWithItems"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;endBatch()V"))
    private void pt$marks(MultiBufferSource.BufferSource source, Operation<Void> original) {
        original.call(source);
        MarkQueue.drawAfter(source);
    }
}
