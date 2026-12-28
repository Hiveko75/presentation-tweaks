package io.github.hiveko.presentationtweaks.mixin.bloom;

import io.github.hiveko.presentationtweaks.bloom.BloomItemGlow;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Bloom: tells the item glow when the world is drawn. {@code renderLevel} draws the world and, at its end, the hand;
 * both go into the high-precision main picture. Everything after it (the inventory, the hotbar, the player in the
 * inventory screen) is drawn into ordinary pictures, where a mark would be read as transparency.
 */
@Mixin(GameRenderer.class)
public abstract class BloomWorldFrameMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void pt$frame(CallbackInfo ci) {
        BloomItemGlow.world(false);
    }

    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void pt$worldStarts(CallbackInfo ci) {
        BloomItemGlow.world(true);
    }

    @Inject(method = "renderLevel", at = @At("RETURN"))
    private void pt$worldEnds(CallbackInfo ci) {
        BloomItemGlow.world(false);
    }
}
