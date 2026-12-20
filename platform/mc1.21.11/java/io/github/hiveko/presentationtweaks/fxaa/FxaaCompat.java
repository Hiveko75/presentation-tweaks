package io.github.hiveko.presentationtweaks.fxaa;

/**
 * FXAA, what differs between Minecraft versions (1.21.11): not there yet. The switch is greyed out with "Not
 * available in this Minecraft version", and no hook is in this version's mixin list.
 */
public final class FxaaCompat {
    /** FXAA is not there in this Minecraft version. */
    public static final boolean AVAILABLE = false;

    private FxaaCompat() {}

    /** The setting changed: nothing to do here. */
    public static void retry() {}
}
