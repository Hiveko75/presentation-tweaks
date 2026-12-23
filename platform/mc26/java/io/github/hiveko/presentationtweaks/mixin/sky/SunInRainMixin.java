package io.github.hiveko.presentationtweaks.mixin.sky;

import com.llamalad7.mixinextras.sugar.Local;
import io.github.hiveko.presentationtweaks.sky.SunInRain;
import net.minecraft.client.renderer.SkyRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Sun in the rain (Minecraft 1.21.11 and 26.x): the strength the sun and the moon are drawn with, the fourth of this
 * method's five numbers (sun, moon and star angle, this one, star brightness). The first one is the sun's angle, 0
 * when it is straight up. Changed where the method starts, so that a mod which draws the sun itself after it, as
 * Atmospherics does, gets the same number.
 */
@Mixin(SkyRenderer.class)
public abstract class SunInRainMixin {
    @ModifyVariable(method = "renderSunMoonAndStars", at = @At("HEAD"), argsOnly = true, ordinal = 3)
    private float presentationTweaks$sunInRain(float strength, @Local(argsOnly = true, ordinal = 0) float sunAngle) {
        return SunInRain.strength(strength, (float) Math.cos(sunAngle));
    }
}
