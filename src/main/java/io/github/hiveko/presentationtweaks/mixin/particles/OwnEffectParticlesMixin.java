package io.github.hiveko.presentationtweaks.mixin.particles;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.hiveko.presentationtweaks.Tweaks;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Hide own effect particles: the swirls of your own potion effects are not spawned while you look through your own
 * eyes. Other players, mobs and your own player in third person or seen from a spectated entity keep them. Only the
 * client's own world is affected (the built-in server of single player spawns none of these itself).
 */
@Mixin(LivingEntity.class)
public abstract class OwnEffectParticlesMixin {
    @WrapOperation(method = "tickEffects", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"))
    private void presentationTweaks$hideOwn(Level level, ParticleOptions particle, double x, double y, double z,
                                       double dx, double dy, double dz, Operation<Void> original) {
        if (Tweaks.hideOwnEffectParticles() && level.isClientSide()) {
            Minecraft mc = Minecraft.getInstance();
            Object self = this;
            if (mc.player != null && self == mc.player && mc.getCameraEntity() == self
                    && mc.options.getCameraType().isFirstPerson()) {
                return;
            }
        }
        original.call(level, particle, x, y, z, dx, dy, dz);
    }
}
