package io.github.hiveko.presentationtweaks.mixin.bloom;

import io.github.hiveko.presentationtweaks.bloom.BloomParticles;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.FlameParticle;
import net.minecraft.client.particle.GlowParticle;
import net.minecraft.client.particle.LavaParticle;
import net.minecraft.client.particle.PortalParticle;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Bloom: the tag of the solid glowing particles (see {@link BloomParticles}). Flames of every kind, lava sparks,
 * glow particles (glow squid, wax, electric spark) and portal particles, the reverse portal ones included. Set
 * once, when the particle is made; none of these classes changes its alpha afterwards.
 */
@Mixin({FlameParticle.class, LavaParticle.class, GlowParticle.class, PortalParticle.class})
public abstract class BloomParticleTagMixin extends SingleQuadParticle {
    protected BloomParticleTagMixin(ClientLevel level, double x, double y, double z, TextureAtlasSprite sprite) {
        super(level, x, y, z, sprite);
    }

    @Inject(method = "<init>", at = @At("RETURN"))
    private void pt$tag(CallbackInfo ci) {
        if (this.alpha == 1f && BloomParticles.tagging()) this.alpha = BloomParticles.TAG;
    }
}
