package io.github.hiveko.presentationtweaks.mixin.bloom;

import io.github.hiveko.presentationtweaks.bloom.BloomItemGlow;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Bloom: the drawing entry the game makes for an item's faces, solid or see-through, is noted with the rule of
 * the layer that is handing them on ({@link BloomItemGlow#submitted(Object)}). The entry is a record; nothing is
 * added to it.
 */
@Mixin(ItemFeatureRenderer.Submit.class)
public abstract class BloomItemSubmitMixin {
    @Inject(method = "<init>", at = @At("RETURN"))
    private void pt$note(CallbackInfo ci) {
        BloomItemGlow.submitted((Object) this);
    }
}
