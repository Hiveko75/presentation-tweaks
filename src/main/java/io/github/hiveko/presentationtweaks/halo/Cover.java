package io.github.hiveko.presentationtweaks.halo;

import java.util.function.Predicate;
import org.joml.Vector3f;

/**
 * How much of the sun or the moon the blocks leave free. Five places are looked at, the middle and four around it, one
 * per frame, so a frame costs one line of sight. The answer moves towards the share of free places within about a
 * tenth of a second, so the halo fades and does not switch.
 */
final class Cover {
    private static final int PLACES = 5;
    /** How far from the middle the other four are, about three and a half degrees: inside the sun's own picture. */
    private static final float SPREAD = 0.06f;
    private static final float FADE_SECONDS = 0.1f;

    private final boolean[] free = new boolean[PLACES];
    private int next;
    private float shown;

    /** One look, and the share that is shown now. {@code open} answers whether a direction is free. */
    float look(Vector3f body, float seconds, Predicate<Vector3f> open) {
        free[next] = open.test(place(body, next));
        next = (next + 1) % PLACES;
        int count = 0;
        for (boolean one : free) if (one) count++;
        float share = count / (float) PLACES;
        shown += (share - shown) * (1f - (float) Math.exp(-seconds / FADE_SECONDS));
        return shown;
    }

    /** The body moves in the plane of x and y, so z is always across it. */
    static Vector3f place(Vector3f body, int index) {
        return switch (index) {
            case 1 -> new Vector3f(body.x, body.y, SPREAD).normalize();
            case 2 -> new Vector3f(body.x, body.y, -SPREAD).normalize();
            case 3 -> new Vector3f(body.x - body.y * SPREAD, body.y + body.x * SPREAD, 0f).normalize();
            case 4 -> new Vector3f(body.x + body.y * SPREAD, body.y - body.x * SPREAD, 0f).normalize();
            default -> new Vector3f(body);
        };
    }
}
