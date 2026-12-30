package io.github.hiveko.presentationtweaks.mixin.bloom;

import io.github.hiveko.presentationtweaks.bloom.BloomGlowKind;
import net.minecraft.client.particle.EndRodParticle;
import net.minecraft.client.particle.FireflyParticle;
import org.spongepowered.asm.mixin.Mixin;

/** Bloom: which see-through particles move to the glow layer: fireflies, end rod, firework sparks. */
@Mixin(value = {FireflyParticle.class, EndRodParticle.class},
        targets = "net.minecraft.client.particle.FireworkParticles$SparkParticle")
public abstract class BloomGlowKindMixin implements BloomGlowKind {}
