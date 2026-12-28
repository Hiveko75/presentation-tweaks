package io.github.hiveko.presentationtweaks.mixin.bloom;

import io.github.hiveko.presentationtweaks.bloom.BloomShaderGate;
import net.minecraft.client.renderer.ShaderManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Bloom: which set of loaded shaders is in use ({@link BloomShaderGate}). The game makes its post effect cache in
 * two places only: once with the empty set when it starts, and where a finished reload is taken into use, next to
 * the pipeline cache that compiles from the same set from then on. A reload that fails never gets there.
 */
@Mixin(targets = "net.minecraft.client.renderer.ShaderManager$PostChainCache")
public abstract class BloomShaderActiveMixin {
    @Inject(method = "<init>", at = @At("RETURN"))
    private void pt$active(ShaderManager manager, ShaderManager.Configs shaders, CallbackInfo ci) {
        BloomShaderGate.activated(shaders);
    }
}
