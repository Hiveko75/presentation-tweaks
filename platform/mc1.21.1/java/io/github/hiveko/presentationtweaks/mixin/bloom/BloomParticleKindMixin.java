package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.github.hiveko.presentationtweaks.bloom.BloomGlowKind;
import io.github.hiveko.presentationtweaks.bloom.BloomParticles;
import net.minecraft.client.particle.GlowParticle;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SimpleAnimatedParticle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Bloom: the see-through glowing particles are drawn in the glow kind while the bloom marks. End rod and firework
 * sparks share the method of the animated particles with squid ink and totem particles, which stay where they are.
 * The game sorts a particle once, when it is added, so the answer for one particle never changes.
 */
@Mixin({SimpleAnimatedParticle.class, GlowParticle.class})
public abstract class BloomParticleKindMixin {
    @Unique private ParticleRenderType pt$kind;

    @ModifyReturnValue(method = "getRenderType", at = @At("RETURN"))
    private ParticleRenderType pt$glowKind(ParticleRenderType original) {
        if (original != ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT || !(this instanceof BloomGlowKind)) return original;
        if (this.pt$kind == null) this.pt$kind = BloomParticles.expected() ? BloomParticles.GLOW : original;
        return this.pt$kind;
    }
}
