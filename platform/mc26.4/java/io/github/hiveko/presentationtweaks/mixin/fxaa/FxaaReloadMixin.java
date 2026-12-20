package io.github.hiveko.presentationtweaks.mixin.fxaa;

import java.util.concurrent.CompletableFuture;

import io.github.hiveko.presentationtweaks.fxaa.FxaaCompat;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** FXAA (26.4): a pass that failed is tried again after a resource reload (the post chain is loaded anew). */
@Mixin(Minecraft.class)
public abstract class FxaaReloadMixin {
    @Inject(method = "reloadResourcePacks()Ljava/util/concurrent/CompletableFuture;", at = @At("RETURN"))
    private void presentationTweaks$retryFxaaAfterReload(CallbackInfoReturnable<CompletableFuture<Void>> result) {
        Minecraft minecraft = (Minecraft) (Object) this;
        result.getReturnValue().thenRun(() -> minecraft.execute(FxaaCompat::retry));
    }
}
