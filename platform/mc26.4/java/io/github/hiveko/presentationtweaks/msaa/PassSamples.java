package io.github.hiveko.presentationtweaks.msaa;

/** Put on the game's render pass object: the sample count of the pictures it draws into. */
public interface PassSamples {
    void presentationTweaks$setSamples(int samples);
}
