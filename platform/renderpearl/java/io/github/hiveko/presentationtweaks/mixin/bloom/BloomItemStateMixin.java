package io.github.hiveko.presentationtweaks.mixin.bloom;

import io.github.hiveko.presentationtweaks.bloom.BloomItemGlow;
import io.github.hiveko.presentationtweaks.bloom.BloomItemLayer;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Bloom: every layer the game hands out for an item takes the rule of the stack being filled at that moment, or
 * none. Layers are used again from frame to frame, and each time one is handed out its rule is set anew, so no
 * rule is left over from the item it showed before.
 */
@Mixin(ItemStackRenderState.class)
public abstract class BloomItemStateMixin {
    @Inject(method = "newLayer", at = @At("RETURN"))
    private void pt$rule(CallbackInfoReturnable<ItemStackRenderState.LayerRenderState> cir) {
        ((BloomItemLayer) (Object) cir.getReturnValue()).presentationTweaks$rule(BloomItemGlow.current());
    }
}
