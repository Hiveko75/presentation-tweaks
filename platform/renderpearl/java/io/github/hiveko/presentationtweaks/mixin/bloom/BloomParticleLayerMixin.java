package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.github.hiveko.presentationtweaks.bloom.BloomParticleLayer;
import net.minecraft.client.particle.FireflyParticle;
import net.minecraft.client.particle.SimpleAnimatedParticle;
import net.minecraft.client.particle.SingleQuadParticle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Bloom: the see-through glowing particles are drawn in the glow layer while the bloom marks. Fireflies have their
 * own {@code getLayer}; end rod and firework sparks share the one of the animated particles, where the kind is
 * looked at (squid ink and totem particles share it too and stay where they are).
 */
@Mixin({FireflyParticle.class, SimpleAnimatedParticle.class})
public abstract class BloomParticleLayerMixin {
    @ModifyReturnValue(method = "getLayer", at = @At("RETURN"))
    private SingleQuadParticle.Layer pt$glowLayer(SingleQuadParticle.Layer original) {
        return BloomParticleLayer.select(original, this);
    }
}
