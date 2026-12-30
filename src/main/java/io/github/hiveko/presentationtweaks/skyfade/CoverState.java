package io.github.hiveko.presentationtweaks.skyfade;

import java.lang.ref.WeakReference;

/**
 * Where the horizon cover is right now. The values follow their targets a little at a time, so the cover rises and
 * sinks smoothly when the camera goes under water or below the world.
 */
public final class CoverState {
    /** Seconds for the cover to get most of the way (63 %) to its new place. */
    private static final float COVER_SECONDS = 0.35f;

    /** Horizon cover: clear above {@code coverStart}, solid from {@code coverEnd} down (degrees). */
    public float coverStart = -1f, coverEnd = -8f;
    private boolean coverSet;
    private WeakReference<Object> lastLevel = new WeakReference<>(null);

    /** Start at the new world's angles without keeping the previous world alive. */
    void enterLevel(Object level) {
        if (lastLevel.refersTo(level)) return;
        lastLevel = new WeakReference<>(level);
        reset();
    }

    /** Moves the horizon cover towards the given angles. */
    public void cover(float start, float end, float seconds) {
        float k = coverSet ? step(seconds, COVER_SECONDS) : 1f;
        coverStart += (start - coverStart) * k;
        coverEnd += (end - coverEnd) * k;
        coverSet = true;
    }

    /** Forget the current place (new world): the next values are taken at once. */
    public void reset() {
        coverSet = false;
    }

    private static float step(float seconds, float tau) {
        if (seconds <= 0f) return 0f;
        if (seconds > 5f) return 1f;
        return 1f - (float) Math.exp(-seconds / tau);
    }
}
