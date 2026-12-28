package io.github.hiveko.presentationtweaks.mixin.bloom;

import io.github.hiveko.presentationtweaks.bloom.BloomTerrainChecks;
import io.github.hiveko.presentationtweaks.skyfade.TerrainFadePreload;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class BloomTerrainPreloadMixin {
    @Inject(method = "onResourceLoadFinished(Lnet/minecraft/client/GameLoadCookie;)V", at = @At("RETURN"))
    private void pt$prepareTerrain(CallbackInfo ci) {
        BloomTerrainChecks.afterLoad(() -> TerrainFadePreload.bloom(Minecraft.getInstance()));
    }
}
