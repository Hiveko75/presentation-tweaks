package io.github.hiveko.presentationtweaks.mixin.bloom;

import io.github.hiveko.presentationtweaks.bloom.BloomGlowKind;
import net.minecraft.client.particle.EndRodParticle;
import net.minecraft.client.particle.GlowParticle;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Bloom: which see-through particles move to the glow kind: end rod, firework sparks, and the sparks of glow squids,
 * wax and lightning rods, which are see-through on this version.
 */
@Mixin(value = {EndRodParticle.class, GlowParticle.class},
        targets = "net.minecraft.client.particle.FireworkParticles$SparkParticle")
public abstract class BloomGlowKindMixin implements BloomGlowKind {}
