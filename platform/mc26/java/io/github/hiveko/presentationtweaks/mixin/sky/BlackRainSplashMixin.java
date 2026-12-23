package io.github.hiveko.presentationtweaks.mixin.sky;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import io.github.hiveko.presentationtweaks.sky.BlackRain;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Black rain (Minecraft 1.21.11 and 26.x): the splashes where the rain hits the ground. The priority is above the
 * normal 1000, so this runs after Polytone has given the particle the colour a resource pack sets for it.
 */
@Mixin(value = ParticleEngine.class, priority = 1100)
public abstract class BlackRainSplashMixin {
    @ModifyReturnValue(method = "makeParticle", at = @At("RETURN"))
    private Particle presentationTweaks$blackSplash(Particle particle, @Local(argsOnly = true) ParticleOptions options,
            @Local(argsOnly = true, ordinal = 0) double x, @Local(argsOnly = true, ordinal = 1) double y,
            @Local(argsOnly = true, ordinal = 2) double z) {
        if (options.getType() == ParticleTypes.RAIN && particle instanceof SingleQuadParticle quad) {
            float dark = BlackRain.splash(x, y, z);
            if (dark > 0.0F) {
                QuadColorAccessor color = (QuadColorAccessor) quad;
                quad.setColor(BlackRain.mix(color.presentationTweaks$red(), dark),
                        BlackRain.mix(color.presentationTweaks$green(), dark),
                        BlackRain.mix(color.presentationTweaks$blue(), dark));
            }
        }
        return particle;
    }
}
