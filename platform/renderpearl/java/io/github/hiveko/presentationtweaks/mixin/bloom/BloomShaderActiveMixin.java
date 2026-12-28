package io.github.hiveko.presentationtweaks.mixin.bloom;

import io.github.hiveko.presentationtweaks.bloom.BloomShaderGate;
import net.minecraft.client.renderer.ShaderManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Bloom: which set of loaded shaders a reload is about to install ({@link BloomShaderGate#candidate}). The game
 * makes its post effect cache with that set as the first thing in {@code ShaderManager.apply}, before it has
 * checked the required pipelines, so this is only the candidate: {@code apply} can still fail after it, and then
 * the old shaders stay in use. {@link BloomShaderInstalledMixin} is the second step. The cache is also made once
 * with the empty set when the game starts; that set is never installed.
 */
@Mixin(targets = "net.minecraft.client.renderer.ShaderManager$PostChainCache")
public abstract class BloomShaderActiveMixin {
    @Inject(method = "<init>", at = @At("RETURN"))
    private void pt$candidate(ShaderManager manager, ShaderManager.Configs shaders, CallbackInfo ci) {
        BloomShaderGate.candidate(shaders);
    }
}
