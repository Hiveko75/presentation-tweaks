package io.github.hiveko.presentationtweaks.mixin.fxaa;

import io.github.hiveko.presentationtweaks.fxaa.CbbgLastStep;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * FXAA with cbbg: no second rounding of a finished 8-bit picture (see CbbgLastStep). Only let in when cbbg is
 * installed. A cbbg without this method is left alone; its last step then runs as before.
 */
@Pseudo
@Mixin(targets = "com.qb20nh.cbbg.CbbgClient", remap = false)
public abstract class CbbgLastStepMixin {
    @Inject(method = "isEnabled()Z", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void presentationTweaks$nothingLeftToRound(CallbackInfoReturnable<Boolean> cir) {
        if (CbbgLastStep.unnecessary()) cir.setReturnValue(false);
    }
}
