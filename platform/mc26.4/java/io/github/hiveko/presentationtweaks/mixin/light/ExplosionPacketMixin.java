package io.github.hiveko.presentationtweaks.mixin.light;

import io.github.hiveko.presentationtweaks.light.ExplosionLightHook;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Explosion light: where a big explosion happens. The server names the particle of each explosion; the big ones
 * (TNT, creepers, beds, end crystals) come with the explosion emitter, small ones with a single puff and wind
 * charges with their gust, and only the first kind gets a light. The method first moves itself to the client's
 * main thread, so its end is only reached there.
 */
@Mixin(ClientPacketListener.class)
public abstract class ExplosionPacketMixin {
    @Inject(method = "handleExplosion", at = @At("TAIL"))
    private void pt$explosionLight(ClientboundExplodePacket packet, CallbackInfo ci) {
        if (packet.explosionParticle().filter(p -> p.getType() == ParticleTypes.EXPLOSION_EMITTER).isEmpty()) return;
        Vec3 center = packet.center();
        ExplosionLightHook.explosion(Minecraft.getInstance().level, center.x(), center.y(), center.z());
    }
}
