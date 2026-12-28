package io.github.hiveko.presentationtweaks.mixin.bloom;

import io.github.hiveko.presentationtweaks.bloom.BloomItemGlow;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Bloom: the faces of an item model are set on a layer of its drawing data; a listed item's faces are remembered. */
@Mixin(ItemStackRenderState.LayerRenderState.class)
public abstract class BloomItemLayerMixin {
    @Inject(method = "setQuads", at = @At("HEAD"))
    private void pt$faces(ItemQuads quads, CallbackInfo ci) {
        BloomItemGlow.quads(quads);
    }
}
