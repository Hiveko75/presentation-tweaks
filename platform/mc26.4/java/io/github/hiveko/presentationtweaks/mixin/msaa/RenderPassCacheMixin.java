package io.github.hiveko.presentationtweaks.mixin.msaa;

import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import com.mojang.renderpearl.backend.vulkan.RenderPassCache;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import io.github.hiveko.presentationtweaks.msaa.MsaaState;
import io.github.hiveko.presentationtweaks.msaa.SampledPassCache;
import io.github.hiveko.presentationtweaks.msaa.SubpassPreservation;
import org.lwjgl.vulkan.VkSubpassDescription2;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The game's render pass cache knows only one-sample passes. It gets one child cache per sample count; a pass whose
 * pictures are multisampled is answered by the child, which builds the same pass with that count.
 */
@Mixin(RenderPassCache.class)
public abstract class RenderPassCacheMixin implements SampledPassCache {
    @Shadow @Final private VulkanDevice device;

    @Unique private final Map<Integer, RenderPassCache> presentationTweaks$children = new HashMap<>();
    @Unique private int presentationTweaks$samples = 1;

    @Override
    public void presentationTweaks$setSamples(int samples) {
        presentationTweaks$samples = samples;
    }

    @Override
    public synchronized RenderPassCache presentationTweaks$forSamples(int samples) {
        if (samples == presentationTweaks$samples) return (RenderPassCache) (Object) this;
        RenderPassCache child = presentationTweaks$children.get(samples);
        if (child == null) {
            child = new RenderPassCache(device);
            ((SampledPassCache) child).presentationTweaks$setSamples(samples);
            presentationTweaks$children.put(samples, child);
        }
        return child;
    }

    @Inject(method = "getRenderPass(Lcom/mojang/renderpearl/api/pipeline/RenderPassLayout;Ljava/util/List;)J",
            at = @At("HEAD"), cancellable = true)
    private void presentationTweaks$select(RenderPassLayout layout, List<RenderPassDescriptor.Attachment> attachments,
            CallbackInfoReturnable<Long> cir) {
        if (presentationTweaks$samples != 1 || attachments.isEmpty()) return;
        int samples = MsaaState.sampleCount(attachments.getFirst().textureView());
        if (samples > 1) {
            cir.setReturnValue(presentationTweaks$forSamples(samples).getRenderPass(layout, attachments));
        }
    }

    @ModifyArg(method = "getRenderPass(Lcom/mojang/renderpearl/api/pipeline/RenderPassLayout;Lcom/mojang/renderpearl/backend/vulkan/RenderPassCache$PermutationKey;)J",
            index = 0, at = @At(value = "INVOKE",
            target = "Lorg/lwjgl/vulkan/VkAttachmentDescription2;samples(I)Lorg/lwjgl/vulkan/VkAttachmentDescription2;"))
    private int presentationTweaks$attachmentSamples(int original) {
        return presentationTweaks$samples == 1 ? original : presentationTweaks$samples;
    }

    @ModifyArg(method = "getRenderPass(Lcom/mojang/renderpearl/api/pipeline/RenderPassLayout;Lcom/mojang/renderpearl/backend/vulkan/RenderPassCache$PermutationKey;)J",
            index = 0, at = @At(value = "INVOKE",
            target = "Lorg/lwjgl/vulkan/VkRenderPassCreateInfo2;pSubpasses(Lorg/lwjgl/vulkan/VkSubpassDescription2$Buffer;)Lorg/lwjgl/vulkan/VkRenderPassCreateInfo2;"))
    private VkSubpassDescription2.Buffer presentationTweaks$preserveAfterFirstUse(VkSubpassDescription2.Buffer subpasses) {
        if (presentationTweaks$samples != 1) SubpassPreservation.removePrematureReferences(subpasses);
        return subpasses;
    }

    @Inject(method = "destroy", at = @At("HEAD"))
    private synchronized void presentationTweaks$destroyChildren(CallbackInfo ci) {
        for (RenderPassCache child : presentationTweaks$children.values()) child.destroy();
        presentationTweaks$children.clear();
    }
}
