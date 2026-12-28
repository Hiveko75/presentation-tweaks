package io.github.hiveko.presentationtweaks.skyfade.mixin;

import io.github.hiveko.presentationtweaks.skyfade.SkyFade;
import io.github.hiveko.presentationtweaks.skyfade.TerrainFadePreload;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class TerrainPreloadMixin {
    @Inject(method = "onResourceLoadFinished(Lnet/minecraft/client/GameLoadCookie;)V", at = @At("RETURN"))
    private void skyFade$afterLoad(CallbackInfo ci) {
        try {
            TerrainFadePreload.run((Minecraft) (Object) this);
        } catch (RuntimeException | LinkageError failure) {
            SkyFade.LOGGER.warn("Skipping optional terrain preload", failure);
        }
    }
}
