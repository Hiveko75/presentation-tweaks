package io.github.hiveko.presentationtweaks.mixin.fxaa;

import io.github.hiveko.presentationtweaks.fxaa.FxaaCompat;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * FXAA and bloom: when the game has finished loading its resources, the post chains are built ahead (see
 * FxaaPostEffect.preload). The place Modpack Patches used for the same step.
 */
@Mixin(Minecraft.class)
public abstract class FxaaPreloadMixin {
    @Inject(method = "onResourceLoadFinished(Lnet/minecraft/client/GameLoadCookie;)V", at = @At("RETURN"))
    private void presentationTweaks$prepareChains(CallbackInfo ci) {
        FxaaCompat.preload((Minecraft) (Object) this);
    }
}
