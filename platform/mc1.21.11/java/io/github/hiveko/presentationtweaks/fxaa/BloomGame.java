package io.github.hiveko.presentationtweaks.fxaa;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;

/** What {@link BloomPass} asks of the game and Minecraft 1.21.11 answers in its own way. */
public final class BloomGame {
    private static final Matrix4f PROJECTION = new Matrix4f();
    private static boolean known = false;

    private BloomGame() {}

    static boolean improvedTransparency(Minecraft mc) {
        return mc.options != null && mc.options.improvedTransparency().get();
    }

    /** This version draws with OpenGL's own depth range, -1 to 1. */
    static boolean zeroToOne() { return false; }

    /** The game does not keep the projection, so it is noted when the world is about to be drawn with it. */
    public static void worldProjection(Matrix4f projection) {
        PROJECTION.set(projection);
        known = true;
    }

    /** The projection the world of this frame was drawn with. */
    static Matrix4f projection(GameRenderer renderer) {
        return known ? PROJECTION : null;
    }
}
