package io.github.hiveko.presentationtweaks.mixin.light;

import io.github.hiveko.presentationtweaks.light.ExplosionLightHook;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.world.level.Explosion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Explosion light: where a big explosion happens. In 1.21 and 1.21.1 the server names two particles, a small and a
 * large one, and the client picks one in {@code Explosion.finalizeExplosion}: the small one below a power of 2 or
 * when the explosion leaves the blocks alone. The same choice is made here, and only an explosion that is drawn
 * with the explosion emitter (TNT, creepers, beds, end crystals) gets a light; a wind charge's large particle is
 * its gust. The method first moves itself to the client's main thread, so its end is only reached there.
 */
@Mixin(ClientPacketListener.class)
public abstract class ExplosionPacketMixin {
    @Inject(method = "handleExplosion", at = @At("TAIL"))
    private void pt$explosionLight(ClientboundExplodePacket packet, CallbackInfo ci) {
        if (packet.getPower() < 2f || packet.getBlockInteraction() == Explosion.BlockInteraction.KEEP) return;
        if (packet.getLargeExplosionParticles().getType() != ParticleTypes.EXPLOSION_EMITTER) return;
        ExplosionLightHook.explosion(Minecraft.getInstance().level, packet.getX(), packet.getY(), packet.getZ());
    }
}
