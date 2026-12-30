package io.github.hiveko.presentationtweaks.bloom;

/**
 * Whether "only in the dark" is applied in the world now shown. Minecraft 1.21.1 has no End flashes, which are what
 * the newer versions make an exception for, so this is the setting alone.
 */
public final class BloomDark {
    private BloomDark() {}

    public static boolean test() { return BloomSettings.onlyInTheDark(); }
}
