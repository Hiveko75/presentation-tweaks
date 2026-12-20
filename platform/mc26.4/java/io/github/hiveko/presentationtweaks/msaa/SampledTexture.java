package io.github.hiveko.presentationtweaks.msaa;

/** Put on the game's Vulkan texture class: how many samples per pixel the texture was made with. */
public interface SampledTexture {
    int presentationTweaks$sampleCount();
}
