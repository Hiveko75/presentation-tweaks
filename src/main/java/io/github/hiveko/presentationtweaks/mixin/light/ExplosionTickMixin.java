package io.github.hiveko.presentationtweaks.mixin.light;

import io.github.hiveko.presentationtweaks.light.ExplosionLightHook;
import java.util.function.BooleanSupplier;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Explosion light: the lights count the ticks of the client's world, at the start of each one, so that a new level
 * is in place before LambDynamicLights looks at its lights at the end of the tick.
 */
@Mixin(ClientLevel.class)
public abstract class ExplosionTickMixin {
    @Inject(method = "tick(Ljava/util/function/BooleanSupplier;)V", at = @At("HEAD"))
    private void pt$explosionLights(BooleanSupplier haveTime, CallbackInfo ci) {
        ExplosionLightHook.tick(this);
    }
}
