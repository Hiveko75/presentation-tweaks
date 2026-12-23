package io.github.hiveko.presentationtweaks.mixin.sky;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import io.github.hiveko.presentationtweaks.sky.SunInRain;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Sun in the rain (Minecraft 1.21.1): the game draws the sun and the moon with 1 minus the rain level it asks for
 * here. The stars use the same number, but they are out while the sun is up.
 */
@Mixin(LevelRenderer.class)
public abstract class SunInRainMixin {
    @ModifyExpressionValue(method = "renderSky", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;getRainLevel(F)F"))
    private float presentationTweaks$sunInRain(float rain, @Local(argsOnly = true) float partialTick) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return rain;
        double angle = level.getTimeOfDay(partialTick) * Math.PI * 2.0;
        return 1.0F - SunInRain.strength(1.0F - rain, (float) Math.cos(angle));
    }
}
