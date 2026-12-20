package io.github.hiveko.presentationtweaks.msaa;

import com.mojang.renderpearl.backend.vulkan.RenderPassCache;

/** Put on the game's Vulkan render pass cache: one child cache per sample count. */
public interface SampledPassCache {
    void presentationTweaks$setSamples(int samples);

    RenderPassCache presentationTweaks$forSamples(int samples);
}
