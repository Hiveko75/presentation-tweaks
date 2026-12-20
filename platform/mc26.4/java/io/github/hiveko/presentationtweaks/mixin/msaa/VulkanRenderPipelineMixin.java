package io.github.hiveko.presentationtweaks.mixin.msaa;

import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import com.mojang.renderpearl.backend.vulkan.RenderPassCache;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import io.github.hiveko.presentationtweaks.msaa.MsaaPipelines;
import io.github.hiveko.presentationtweaks.msaa.SampledPassCache;
import org.lwjgl.vulkan.VkPipelineMultisampleStateCreateInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** A pipeline copy made for a multisampled pass is built with that sample count and against a fitting pass. */
@Mixin(targets = "com.mojang.renderpearl.backend.vulkan.VulkanRenderPipeline")
public abstract class VulkanRenderPipelineMixin {
    @Redirect(method = "compile", at = @At(value = "INVOKE",
            target = "Lcom/mojang/renderpearl/backend/vulkan/RenderPassCache;getRenderPass(Lcom/mojang/renderpearl/api/pipeline/RenderPassLayout;)J"))
    private static long presentationTweaks$passForSamples(RenderPassCache cache, RenderPassLayout layout,
            VulkanDevice device, CompiledRenderPipeline.CreateInfo createInfo) {
        int samples = MsaaPipelines.samplesFor(createInfo.name(), 1);
        if (samples > 1) cache = ((SampledPassCache) cache).presentationTweaks$forSamples(samples);
        return cache.getRenderPass(layout);
    }

    @Redirect(method = "compile", at = @At(value = "INVOKE",
            target = "Lorg/lwjgl/vulkan/VkPipelineMultisampleStateCreateInfo;rasterizationSamples(I)Lorg/lwjgl/vulkan/VkPipelineMultisampleStateCreateInfo;"))
    private static VkPipelineMultisampleStateCreateInfo presentationTweaks$pipelineSamples(
            VkPipelineMultisampleStateCreateInfo state, int original, VulkanDevice device,
            CompiledRenderPipeline.CreateInfo createInfo) {
        return state.rasterizationSamples(MsaaPipelines.samplesFor(createInfo.name(), original));
    }
}
