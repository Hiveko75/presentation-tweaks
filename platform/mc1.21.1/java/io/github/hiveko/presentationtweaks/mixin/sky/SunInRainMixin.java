package io.github.hiveko.presentationtweaks.mixin.sky;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import io.github.hiveko.presentationtweaks.sky.SunInRain;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Sun and moon in the rain (Minecraft 1.21.1): the game draws the sun and the moon with 1 minus the rain level it asks
 * for here. It multiplies the stars with the same number, so they are given back their own strength in the second hook
 * and stay hidden in rain.
 */
@Mixin(LevelRenderer.class)
public abstract class SunInRainMixin {
    @ModifyExpressionValue(method = "renderSky", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;getRainLevel(F)F"))
    private float presentationTweaks$sunInRain(float rain, @Local(argsOnly = true) float partialTick) {
        return 1.0F - presentationTweaks$strength(rain, partialTick);
    }

    @ModifyExpressionValue(method = "renderSky", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;getStarBrightness(F)F"))
    private float presentationTweaks$starsAsBefore(float stars, @Local(argsOnly = true) float partialTick) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || stars <= 0.0F) return stars;
        float rain = level.getRainLevel(partialTick);
        float raised = presentationTweaks$strength(rain, partialTick);
        return raised > 1.0F - rain ? stars * (1.0F - rain) / raised : stars;
    }

    @Unique
    private static float presentationTweaks$strength(float rain, float partialTick) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return 1.0F - rain;
        // The moon stands opposite the sun.
        float sunHeight = (float) Math.cos(level.getTimeOfDay(partialTick) * Math.PI * 2.0);
        return SunInRain.strength(1.0F - rain, sunHeight, -sunHeight);
    }
}
