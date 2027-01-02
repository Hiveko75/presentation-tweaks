package io.github.hiveko.presentationtweaks.skyfade.mixin;

import io.github.hiveko.presentationtweaks.skyfade.SkyExtras;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The end of the game's Overworld sky pass, for the horizon cover under water with Atmospherics. The higher priority
 * puts it after what Atmospherics adds at the same place.
 */
@Mixin(value = LevelRenderer.class, priority = 1100)
public abstract class SkyEndMixin {
    @Inject(method = "lambda$addSkyPass$0", at = @At("TAIL"), require = 0)
    private static void skyFade$skyEnd(CallbackInfo ci) {
        SkyExtras.skyEnd();
    }
}
