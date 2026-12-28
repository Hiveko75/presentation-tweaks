package io.github.hiveko.presentationtweaks.bloom;

/** A draw type of the bloom's mark draws. Implemented on the game's draw type class by {@code BloomMarkTypeMixin}. */
public interface BloomMarkType {
    /** From now on this draw type is never merged into an earlier draw of the same type. */
    void presentationTweaks$markOnly();
}
