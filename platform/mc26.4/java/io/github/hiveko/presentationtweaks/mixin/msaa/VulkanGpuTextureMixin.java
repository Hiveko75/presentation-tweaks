package io.github.hiveko.presentationtweaks.mixin.msaa;

import io.github.hiveko.presentationtweaks.msaa.MsaaState;
import io.github.hiveko.presentationtweaks.msaa.SampledTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The game always makes Vulkan pictures with one sample per pixel. Inside {@link MsaaState#withTextureSamples} the
 * count is the scope's, and the texture remembers it.
 */
@Mixin(targets = "com.mojang.renderpearl.backend.vulkan.VulkanGpuTexture")
public abstract class VulkanGpuTextureMixin implements SampledTexture {
    @Unique
    private int presentationTweaks$samples = 1;

    @ModifyArg(method = "<init>", index = 0, at = @At(value = "INVOKE",
            target = "Lorg/lwjgl/vulkan/VkImageCreateInfo;samples(I)Lorg/lwjgl/vulkan/VkImageCreateInfo;"))
    private int presentationTweaks$scopedSamples(int original) {
        return MsaaState.textureSamples(original);
    }

    @Inject(method = "<init>", at = @At("RETURN"))
    private void presentationTweaks$rememberSamples(CallbackInfo ci) {
        presentationTweaks$samples = MsaaState.scopedTextureSamples();
    }

    @Override
    public int presentationTweaks$sampleCount() {
        return presentationTweaks$samples;
    }
}
