package io.github.hiveko.presentationtweaks.msaa;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.backend.vulkan.VulkanCommandEncoder;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.mojang.renderpearl.backend.vulkan.VulkanGpuTexture;
import io.github.hiveko.presentationtweaks.mixin.msaa.FrontendGpuDeviceAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.KHRSynchronization2;
import org.lwjgl.vulkan.VK10;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkDependencyInfo;
import org.lwjgl.vulkan.VkImageMemoryBarrier2;
import org.lwjgl.vulkan.VkImageResolve;
import org.lwjgl.vulkan.VkPhysicalDeviceProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Draws the world into a multisampled picture and brings it down into the game's main picture afterwards.
 *
 * <p>While the world is drawn, the main target answers with this picture's textures (the render target hook), so
 * the game, Sodium and other mods draw into it without knowing. Right after the world the samples are averaged into
 * the real main picture with Vulkan's resolve command; hand, HUD and post effects then work on that as always.
 *
 * <p>The multisampled picture takes the main picture's own formats. Vulkan's resolve needs both in one format, and
 * a mod such as cbbg makes the main picture 16 bit.
 *
 * <p>Limits of this first version: only on Vulkan; not with Improved Transparency (later passes would read a
 * multisampled depth); depth copies from or to the main target are skipped while the world is drawn; the hand is
 * not smoothed. Any failure switches it off until the game is restarted, so a broken frame does not repeat.
 *
 * <p>After Salt's Anti Aliasing ({@code VulkanSceneMsaaController}; Salt and Fries, MIT). See msaa-LICENSE.txt.
 */
public final class SceneMsaa {
    private static final Logger LOGGER = LoggerFactory.getLogger("Presentation Tweaks");
    private static final String LABEL = "Presentation Tweaks MSAA scene";

    private static boolean active;
    private static boolean failed;
    private static boolean saidWhyOff;
    private static TextureTarget msaaTarget;
    private static int targetSamples = 1;
    private static GpuFormat targetColor;
    private static GpuFormat targetDepth;
    private static RenderTarget main;

    private SceneMsaa() {}

    /** Before the world is drawn. Decides whether this frame is multisampled and gets the picture ready. */
    public static void begin(GameRenderer renderer) {
        active = false;
        main = null;
        int requested = Msaa.samplesToDraw();
        if (requested <= 1 || failed) {
            release();
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) return;
        try {
            VulkanDevice device = vulkanDevice();
            if (device == null) {
                off("the game is not drawing with Vulkan");
                return;
            }
            if (!MsaaHooks.complete()) {
                off("these hooks did not go in: " + MsaaHooks.missing());
                return;
            }
            if (minecraft.options.improvedTransparency().get()) {
                off("Improved Transparency is on");
                release();
                return;
            }
            RenderTarget mainTarget = renderer.mainRenderTarget();
            if (mainTarget == null || !mainTarget.hasDepth() || mainTarget.width <= 0 || mainTarget.height <= 0
                    || mainTarget.getColorTexture() == null || mainTarget.getDepthTexture() == null) {
                return;
            }
            int samples = supportedSamples(device, requested);
            if (samples <= 1) {
                off("the graphics card offers no multisampling for these pictures");
                return;
            }
            ensureTarget(mainTarget.width, mainTarget.height, samples,
                    mainTarget.getColorTexture().getFormat(), mainTarget.getDepthTexture().getFormat());
            main = mainTarget;
            active = true;
            if (saidWhyOff) {
                saidWhyOff = false;
                LOGGER.info("MSAA is on again");
            }
        } catch (RuntimeException e) {
            fail("getting the multisampled picture ready", e);
        }
    }

    /** Right after the world was drawn: average the samples into the real main picture. */
    public static void end() {
        if (!active) return;
        active = false;
        RenderTarget target = main;
        main = null;
        try {
            if (target != null && msaaTarget != null && target.getColorTexture() != null
                    && msaaTarget.getColorTexture() != null) {
                resolveColor(msaaTarget, target);
            }
        } catch (RuntimeException e) {
            fail("bringing the multisampled picture down", e);
        }
    }

    /** The game renderer's main target while the world is drawn, or null. */
    public static RenderTarget sceneTarget() {
        return active ? msaaTarget : null;
    }

    /** What stands in for {@code target} while the world is drawn, or null. */
    public static RenderTarget mapped(RenderTarget target) {
        return active && target == main ? msaaTarget : null;
    }

    /** True when a depth copy touches the main target while the world is drawn; such a copy is skipped. */
    public static boolean skipDepthCopy(RenderTarget to, RenderTarget from) {
        return active && (to == main || from == main || to == msaaTarget || from == msaaTarget);
    }

    /** Frees the multisampled picture. */
    public static void release() {
        active = false;
        main = null;
        if (msaaTarget != null) {
            try {
                msaaTarget.destroyBuffers();
            } catch (RuntimeException e) {
                LOGGER.warn("MSAA: could not free the multisampled picture", e);
            }
            msaaTarget = null;
            targetSamples = 1;
        }
    }

    private static void ensureTarget(int width, int height, int samples, GpuFormat color, GpuFormat depth) {
        if (msaaTarget != null && (targetSamples != samples || targetColor != color || targetDepth != depth)) {
            release();
        }
        if (msaaTarget == null) {
            msaaTarget = MsaaState.withTextureSamples(samples,
                    () -> new TextureTarget(LABEL, width, height, color, depth));
            targetSamples = samples;
            targetColor = color;
            targetDepth = depth;
            LOGGER.info("MSAA: {}x picture of {} x {}, colour {}, depth {}", samples, width, height, color, depth);
        } else if (msaaTarget.width != width || msaaTarget.height != height) {
            MsaaState.withTextureSamples(samples, () -> {
                msaaTarget.resize(width, height);
                return null;
            });
        }
        if (MsaaState.sampleCount(msaaTarget.getColorTexture()) != samples
                || MsaaState.sampleCount(msaaTarget.getDepthTexture()) != samples) {
            throw new IllegalStateException("the picture did not come out with " + samples + " samples");
        }
    }

    /** The highest of 8, 4, 2 that is asked for and that the card offers for both colour and depth pictures. */
    private static int supportedSamples(VulkanDevice device, int requested) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkPhysicalDeviceProperties properties = VkPhysicalDeviceProperties.calloc(stack);
            VK10.vkGetPhysicalDeviceProperties(device.vkDevice().getPhysicalDevice(), properties);
            int mask = properties.limits().framebufferColorSampleCounts()
                    & properties.limits().framebufferDepthSampleCounts();
            for (int samples = Math.min(requested, 8); samples > 1; samples >>= 1) {
                if ((mask & samples) != 0) return samples; // VK_SAMPLE_COUNT_n_BIT has the value n
            }
            return 1;
        }
    }

    private static VulkanDevice vulkanDevice() {
        GpuDevice device = RenderSystem.tryGetDevice();
        if (!(device instanceof FrontendGpuDeviceAccessor accessor)) return null;
        return accessor.presentationTweaks$backend() instanceof VulkanDevice vulkan ? vulkan : null;
    }

    private static void resolveColor(TextureTarget source, RenderTarget target) {
        GpuTexture from = source.getColorTexture();
        GpuTexture to = target.getColorTexture();
        if (!(from instanceof VulkanGpuTexture sourceTexture) || !(to instanceof VulkanGpuTexture targetTexture)) {
            throw new IllegalStateException("the pictures are not Vulkan textures");
        }
        if (MsaaState.sampleCount(from) <= 1 || MsaaState.sampleCount(to) != 1) {
            throw new IllegalStateException("wrong sample counts: " + MsaaState.sampleCount(from) + " into "
                    + MsaaState.sampleCount(to));
        }
        if (from.getFormat() != to.getFormat() || from.getWidth(0) != to.getWidth(0)
                || from.getHeight(0) != to.getHeight(0)) {
            throw new IllegalStateException("the pictures differ: " + from.getFormat() + " " + from.getWidth(0) + "x"
                    + from.getHeight(0) + " into " + to.getFormat() + " " + to.getWidth(0) + "x" + to.getHeight(0));
        }
        VulkanDevice device = vulkanDevice();
        if (device == null) throw new IllegalStateException("no Vulkan device");
        VulkanCommandEncoder encoder = device.createCommandEncoder();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkCommandBuffer commands = encoder.allocateAndBeginTransientCommandBuffer();
            VkImageMemoryBarrier2.Buffer before = VkImageMemoryBarrier2.calloc(2, stack);
            barrier(before.get(0), sourceTexture,
                    KHRSynchronization2.VK_PIPELINE_STAGE_2_COLOR_ATTACHMENT_OUTPUT_BIT_KHR,
                    KHRSynchronization2.VK_ACCESS_2_COLOR_ATTACHMENT_WRITE_BIT_KHR,
                    KHRSynchronization2.VK_PIPELINE_STAGE_2_RESOLVE_BIT_KHR,
                    KHRSynchronization2.VK_ACCESS_2_TRANSFER_READ_BIT_KHR);
            barrier(before.get(1), targetTexture,
                    KHRSynchronization2.VK_PIPELINE_STAGE_2_COLOR_ATTACHMENT_OUTPUT_BIT_KHR,
                    KHRSynchronization2.VK_ACCESS_2_COLOR_ATTACHMENT_WRITE_BIT_KHR,
                    KHRSynchronization2.VK_PIPELINE_STAGE_2_RESOLVE_BIT_KHR,
                    KHRSynchronization2.VK_ACCESS_2_TRANSFER_WRITE_BIT_KHR);
            KHRSynchronization2.vkCmdPipelineBarrier2KHR(commands,
                    VkDependencyInfo.calloc(stack).sType$Default().pImageMemoryBarriers(before));

            VkImageResolve.Buffer region = VkImageResolve.calloc(1, stack);
            region.srcSubresource().aspectMask(VK10.VK_IMAGE_ASPECT_COLOR_BIT).mipLevel(0).baseArrayLayer(0)
                    .layerCount(1);
            region.dstSubresource().aspectMask(VK10.VK_IMAGE_ASPECT_COLOR_BIT).mipLevel(0).baseArrayLayer(0)
                    .layerCount(1);
            region.srcOffset().set(0, 0, 0);
            region.dstOffset().set(0, 0, 0);
            region.extent().set(target.width, target.height, 1);
            VK10.vkCmdResolveImage(commands, sourceTexture.vkImage(), VK10.VK_IMAGE_LAYOUT_GENERAL,
                    targetTexture.vkImage(), VK10.VK_IMAGE_LAYOUT_GENERAL, region);

            VkImageMemoryBarrier2.Buffer after = VkImageMemoryBarrier2.calloc(2, stack);
            barrier(after.get(0), sourceTexture,
                    KHRSynchronization2.VK_PIPELINE_STAGE_2_RESOLVE_BIT_KHR,
                    KHRSynchronization2.VK_ACCESS_2_TRANSFER_READ_BIT_KHR,
                    KHRSynchronization2.VK_PIPELINE_STAGE_2_ALL_COMMANDS_BIT_KHR,
                    KHRSynchronization2.VK_ACCESS_2_MEMORY_READ_BIT_KHR);
            barrier(after.get(1), targetTexture,
                    KHRSynchronization2.VK_PIPELINE_STAGE_2_RESOLVE_BIT_KHR,
                    KHRSynchronization2.VK_ACCESS_2_TRANSFER_WRITE_BIT_KHR,
                    KHRSynchronization2.VK_PIPELINE_STAGE_2_COLOR_ATTACHMENT_OUTPUT_BIT_KHR
                            | KHRSynchronization2.VK_PIPELINE_STAGE_2_FRAGMENT_SHADER_BIT_KHR,
                    KHRSynchronization2.VK_ACCESS_2_COLOR_ATTACHMENT_READ_BIT_KHR
                            | KHRSynchronization2.VK_ACCESS_2_COLOR_ATTACHMENT_WRITE_BIT_KHR
                            | KHRSynchronization2.VK_ACCESS_2_SHADER_SAMPLED_READ_BIT_KHR);
            KHRSynchronization2.vkCmdPipelineBarrier2KHR(commands,
                    VkDependencyInfo.calloc(stack).sType$Default().pImageMemoryBarriers(after));

            int result = VK10.vkEndCommandBuffer(commands);
            if (result != VK10.VK_SUCCESS) throw new IllegalStateException("vkEndCommandBuffer answered " + result);
            encoder.execute(commands);
        }
    }

    private static void barrier(VkImageMemoryBarrier2 barrier, VulkanGpuTexture texture, long fromStage,
            long fromAccess, long toStage, long toAccess) {
        barrier.sType$Default()
                .srcStageMask(fromStage).srcAccessMask(fromAccess)
                .dstStageMask(toStage).dstAccessMask(toAccess)
                .oldLayout(VK10.VK_IMAGE_LAYOUT_GENERAL).newLayout(VK10.VK_IMAGE_LAYOUT_GENERAL)
                .srcQueueFamilyIndex(VK10.VK_QUEUE_FAMILY_IGNORED).dstQueueFamilyIndex(VK10.VK_QUEUE_FAMILY_IGNORED)
                .image(texture.vkImage());
        barrier.subresourceRange().aspectMask(VK10.VK_IMAGE_ASPECT_COLOR_BIT).baseMipLevel(0).levelCount(1)
                .baseArrayLayer(0).layerCount(1);
    }

    /** A pass mixes multisampled and plain pictures: say so once and stop using MSAA after this frame. */
    static void mixedPass(String label, int lowest, int highest) {
        if (failed) return;
        failed = true;
        LOGGER.error("MSAA switched off until the game is restarted: the pass \"{}\" draws into pictures with {} and"
                + " {} samples at once, which this version cannot handle", label, lowest, highest);
    }

    private static void off(String why) {
        if (!saidWhyOff) {
            saidWhyOff = true;
            LOGGER.info("MSAA is set but not used: {}", why);
        }
    }

    private static void fail(String what, RuntimeException e) {
        failed = true;
        LOGGER.error("MSAA switched off until the game is restarted: {} failed", what, e);
        release();
    }
}
