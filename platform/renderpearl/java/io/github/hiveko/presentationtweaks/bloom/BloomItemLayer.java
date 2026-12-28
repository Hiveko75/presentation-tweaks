package io.github.hiveko.presentationtweaks.bloom;

/** Bloom: an item layer carries the rule of the item stack it was filled from ({@link BloomItemGlow}). */
public interface BloomItemLayer {
    void presentationTweaks$rule(byte rule);
}
