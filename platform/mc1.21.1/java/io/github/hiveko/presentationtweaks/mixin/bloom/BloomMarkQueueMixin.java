package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.hiveko.presentationtweaks.bloom.MarkQueue;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Bloom: the places where the game draws everything that waits in its buffer source, for the world and for the hand.
 * The marks of items and mobs come right after ({@link MarkQueue}).
 */
@Mixin({LevelRenderer.class, ItemInHandRenderer.class})
public abstract class BloomMarkQueueMixin {
    @WrapOperation(method = {"renderLevel", "renderHandsWithItems"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;endBatch()V"))
    private void pt$marks(MultiBufferSource.BufferSource source, Operation<Void> original) {
        original.call(source);
        MarkQueue.draw();
    }
}
