package io.github.hiveko.presentationtweaks.mixin.bloom;

import io.github.hiveko.presentationtweaks.bloom.BloomPreload;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Bloom: when the game has finished loading its resources, the post chains are built ahead ({@link BloomPreload}). */
@Mixin(Minecraft.class)
public abstract class BloomPreloadMixin {
    @Inject(method = "onResourceLoadFinished", at = @At("RETURN"))
    private void pt$prepareBloom(CallbackInfo ci) {
        BloomPreload.afterLoad();
    }
}
