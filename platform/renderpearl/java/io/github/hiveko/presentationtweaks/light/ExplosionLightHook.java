package io.github.hiveko.presentationtweaks.light;

/**
 * Between the game hooks and the explosion lights. This class names nothing of LambDynamicLights, so the hooks can
 * call it whether that mod is installed or not; {@link ExplosionLights}, which does, is only loaded by
 * LambDynamicLights itself. All calls come from the client's main thread.
 */
public final class ExplosionLightHook {
    /** What {@link ExplosionLights} does with the hooks' calls. */
    public interface Sink {
        void explosion(Object level, double x, double y, double z);
        void tick(Object level);
    }

    private static volatile Sink sink;

    private ExplosionLightHook() {}

    static void install(Sink lights) { sink = lights; }

    /** The server reported a big explosion (the game answers with its explosion emitter particle). */
    public static void explosion(Object level, double x, double y, double z) {
        Sink lights = sink;
        if (lights != null && level != null && ExplosionLightSettings.on()) lights.explosion(level, x, y, z);
    }

    /** Once per tick of the client's world. */
    public static void tick(Object level) {
        Sink lights = sink;
        if (lights != null) lights.tick(level);
    }
}
