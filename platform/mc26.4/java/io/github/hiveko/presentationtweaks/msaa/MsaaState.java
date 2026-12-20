package io.github.hiveko.presentationtweaks.msaa;

import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;

import java.util.List;
import java.util.function.Supplier;

/**
 * Small pieces of state the hooks share. After Salt's Anti Aliasing ({@code VulkanMsaaState}; Salt and Fries, MIT),
 * cut down to what plain MSAA needs. See msaa-LICENSE.txt.
 */
public final class MsaaState {
    private static final ThreadLocal<Integer> TEXTURE_SAMPLES = ThreadLocal.withInitial(() -> 1);

    private MsaaState() {}

    /** Every Vulkan texture made inside {@code action} on this thread gets {@code samples} samples per pixel. */
    public static <T> T withTextureSamples(int samples, Supplier<T> action) {
        int before = TEXTURE_SAMPLES.get();
        TEXTURE_SAMPLES.set(Math.max(1, samples));
        try {
            return action.get();
        } finally {
            TEXTURE_SAMPLES.set(before);
        }
    }

    /** For the texture hook: the count to create with, the game's own (1) outside a scope. */
    public static int textureSamples(int original) {
        int samples = TEXTURE_SAMPLES.get();
        return samples > 1 ? samples : original;
    }

    public static int scopedTextureSamples() {
        return TEXTURE_SAMPLES.get();
    }

    public static int sampleCount(GpuTextureView view) {
        return view == null ? 1 : sampleCount(view.texture());
    }

    public static int sampleCount(GpuTexture texture) {
        return texture instanceof SampledTexture sampled ? Math.max(1, sampled.presentationTweaks$sampleCount()) : 1;
    }

    /** The sample count of a pass: the highest among the pictures it draws into (they should all agree). */
    public static int passSamples(RenderPassDescriptor descriptor) {
        int samples = 1;
        List<RenderPassDescriptor.Attachment> attachments = descriptor.attachments();
        for (int i = 0; i < attachments.size(); i++) {
            RenderPassDescriptor.Attachment attachment = attachments.get(i);
            if (attachment != null) samples = Math.max(samples, sampleCount(attachment.textureView()));
        }
        return samples;
    }
}
