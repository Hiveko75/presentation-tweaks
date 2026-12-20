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

    /**
     * The sample count of a pass: that of the pictures it draws into. Vulkan wants them all to agree. A pass that
     * mixes a multisampled picture with a plain one (the main colour with some other target's depth, say) cannot
     * be drawn properly; it is reported, and MSAA is off from the next frame on.
     */
    public static int passSamples(RenderPassDescriptor descriptor) {
        int highest = 1;
        int lowest = Integer.MAX_VALUE;
        List<RenderPassDescriptor.Attachment> attachments = descriptor.attachments();
        for (int i = 0; i < attachments.size(); i++) {
            RenderPassDescriptor.Attachment attachment = attachments.get(i);
            if (attachment == null || attachment.textureView() == null) continue;
            int samples = sampleCount(attachment.textureView());
            highest = Math.max(highest, samples);
            lowest = Math.min(lowest, samples);
        }
        if (highest > 1 && lowest != highest) {
            String label;
            try {
                label = descriptor.label() == null ? "?" : descriptor.label().get();
            } catch (RuntimeException e) {
                label = "?";
            }
            SceneMsaa.mixedPass(label, lowest, highest);
        }
        return highest;
    }
}
