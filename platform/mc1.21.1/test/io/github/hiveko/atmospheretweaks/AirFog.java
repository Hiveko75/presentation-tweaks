package io.github.hiveko.atmospheretweaks;

/** The three settings the 1.21.1 compatibility hook looks up. */
public final class AirFog {
    private AirFog() {}

    public static void set(boolean enabled, float start, float end) {
        on = enabled;
        from = start;
        to = end;
    }

    private static boolean on;
    private static float from;
    private static float to;
}
