package io.github.hiveko.presentationtweaks.bloom;

/** Only the first draw of the selected body gets a mark. Render thread only. */
public enum CelestialMark {
    NONE, SUN, MOON;

    private static CelestialMark next = NONE;

    public void start() {
        next = this;
    }

    public static CelestialMark take() {
        CelestialMark body = next;
        next = NONE;
        return body;
    }
}
