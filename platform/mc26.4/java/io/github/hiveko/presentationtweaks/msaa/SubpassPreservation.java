package io.github.hiveko.presentationtweaks.msaa;

import org.lwjgl.vulkan.VkAttachmentReference2;
import org.lwjgl.vulkan.VkSubpassDescription2;

import java.nio.IntBuffer;

/**
 * In a render pass with several subpasses, lets a subpass "preserve" only pictures that an earlier subpass has
 * already used. Salt's Anti Aliasing 1.4 does this for every render pass it builds on Minecraft 26.4, and
 * multisampled passes are kept the same here. Written after that mod's {@code SubpassPreservation}
 * (Salt and Fries, MIT); see msaa-LICENSE.txt.
 */
public final class SubpassPreservation {
    private SubpassPreservation() {}

    public static void removePrematureReferences(VkSubpassDescription2.Buffer subpasses) {
        if (subpasses.remaining() <= 1) return;
        long used = 0L;
        for (int i = subpasses.position(); i < subpasses.limit(); i++) {
            VkSubpassDescription2 subpass = subpasses.get(i);
            IntBuffer preserve = subpass.pPreserveAttachments();
            if (preserve != null) {
                int kept = 0;
                for (int j = 0; j < preserve.limit(); j++) {
                    int attachment = preserve.get(j);
                    if ((used & (1L << attachment)) != 0L) preserve.put(kept++, attachment);
                }
                subpass.pPreserveAttachments(kept == 0 ? null : preserve.limit(kept));
            }
            used |= references(subpass.pInputAttachments()) | references(subpass.pColorAttachments())
                    | references(subpass.pResolveAttachments());
            VkAttachmentReference2 depth = subpass.pDepthStencilAttachment();
            if (depth != null && depth.attachment() >= 0) used |= 1L << depth.attachment();
        }
    }

    private static long references(VkAttachmentReference2.Buffer references) {
        if (references == null) return 0L;
        long bits = 0L;
        for (int i = references.position(); i < references.limit(); i++) {
            int attachment = references.get(i).attachment();
            if (attachment >= 0) bits |= 1L << attachment;
        }
        return bits;
    }
}
