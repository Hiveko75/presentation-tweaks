package io.github.hiveko.presentationtweaks.mixin.bloom;

import io.github.hiveko.presentationtweaks.fxaa.WorldDepth;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Bloom: keeps the world's depth. After the world these versions clear the main depth, so that the hand is drawn over
 * everything, and the bloom pass runs after the hand. Right before that clearing the depth is copied
 * ({@link WorldDepth}), only in a frame the bloom marks.
 */
@Mixin(GameRenderer.class)
public abstract class BloomDepthMixin {
    @Inject(method = "renderLevel", require = 1, at = @At(value = "INVOKE", ordinal = 0,
            target = "Lcom/mojang/blaze3d/systems/CommandEncoder;clearDepthTexture(Lcom/mojang/blaze3d/textures/GpuTexture;D)V"))
    private void pt$keepWorldDepth(CallbackInfo ci) {
        WorldDepth.keep((GameRenderer) (Object) this);
    }
}
