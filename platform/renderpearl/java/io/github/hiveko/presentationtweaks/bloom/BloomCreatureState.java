package io.github.hiveko.presentationtweaks.bloom;

/** Which creature a drawing state was filled from. Implemented on the game's state class by {@code BloomCreatureStateMixin}. */
public interface BloomCreatureState {
    /** The creature's id in the world, or -1 when none was noted. */
    int presentationTweaks$entityId();

    void presentationTweaks$entityId(int id);
}
