package io.github.hiveko.presentationtweaks.mixin.bloom;

import net.minecraft.client.renderer.SkyRenderer;
import org.spongepowered.asm.mixin.Mixin;
import io.github.hiveko.presentationtweaks.bloom.CelestialMark;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Bloom: the sun and the moon. The game draws both, and the End's flash, through one method. Only the draw that
 * {@code renderSun} or {@code renderMoon} starts gets the marking pipeline; the flash keeps the game's.
 */
@Mixin(SkyRenderer.class)
public abstract class CelestialBodyMixin {
    @Inject(method = "renderSun", at = @At("HEAD"))
    private void pt$sun(CallbackInfo ci) {
        CelestialMark.SUN.start();
    }

    @Inject(method = "renderMoon", at = @At("HEAD"))
    private void pt$moon(CallbackInfo ci) {
        CelestialMark.MOON.start();
    }

    @Inject(method = "renderEndFlash", at = @At("HEAD"))
    private void pt$flash(CallbackInfo ci) {
        CelestialMark.NONE.start();
    }
}
