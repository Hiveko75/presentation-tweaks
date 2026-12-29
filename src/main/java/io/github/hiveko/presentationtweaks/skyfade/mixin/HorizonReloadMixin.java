package io.github.hiveko.presentationtweaks.skyfade.mixin;

import java.util.concurrent.CompletableFuture;

import io.github.hiveko.presentationtweaks.skyfade.config.HorizonReload;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Independent of the FXAA reload hook, which can be disabled by another anti-aliasing mod. */
@Mixin(Minecraft.class)
abstract class HorizonReloadMixin {
    @Inject(method = "reloadResourcePacks()Ljava/util/concurrent/CompletableFuture;", at = @At("RETURN"))
    private void skyFade$reloadRequested(CallbackInfoReturnable<CompletableFuture<Void>> result) {
        HorizonReload.requested(result.getReturnValue());
    }
}
