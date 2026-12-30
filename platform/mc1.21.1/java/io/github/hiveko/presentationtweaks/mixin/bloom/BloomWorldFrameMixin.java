package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.hiveko.presentationtweaks.bloom.BloomItemGlow;
import io.github.hiveko.presentationtweaks.bloom.BloomParticles;
import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Bloom: tells the item glow when the world is drawn, and the particle glow whether this frame is marked.
 * {@code renderLevel} draws the world and, at its end, the hand; both go into the high-precision main picture.
 * Everything after it (the inventory, the hotbar) must not be marked. The flag is put back however the method ends.
 *
 * <p>Also keeps the world's depth: before the hand the game clears the main depth, and the bloom pass runs after the
 * hand ({@link BloomPass#keepWorldDepth}).</p>
 */
@Mixin(GameRenderer.class)
public abstract class BloomWorldFrameMixin {
    @WrapMethod(method = "renderLevel")
    private void pt$world(DeltaTracker tracker, Operation<Void> original) {
        BloomParticles.frame(BloomPass.marking());
        boolean before = BloomItemGlow.world(true);
        try {
            original.call(tracker);
        } finally {
            BloomItemGlow.world(before);
        }
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lcom/mojang/blaze3d/systems/RenderSystem;clear(IZ)V"))
    private void pt$keepWorldDepth(CallbackInfo ci) {
        BloomPass.keepWorldDepth();
    }
}
