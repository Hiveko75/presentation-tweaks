package io.github.hiveko.presentationtweaks.mixin.bloom;

import io.github.hiveko.presentationtweaks.bloom.BloomShaderGate;
import net.minecraft.client.renderer.ShaderManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Bloom: a reload's shaders are in use ({@link BloomShaderGate#installed}). At the normal return of
 * {@code ShaderManager.apply}: by then the game has checked the required pipelines and swapped its pipeline cache
 * to the new set. When {@code apply} throws, this is not reached and the old set's answers stay.
 */
@Mixin(ShaderManager.class)
public abstract class BloomShaderInstalledMixin {
    @Inject(method = "apply", at = @At("RETURN"))
    private void pt$installed(CallbackInfo ci) {
        BloomShaderGate.installed();
    }
}
