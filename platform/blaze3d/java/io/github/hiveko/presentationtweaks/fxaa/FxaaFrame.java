package io.github.hiveko.presentationtweaks.fxaa;

import net.minecraft.client.renderer.GameRenderer;

/** Earlier renderers expose the presence of a world through a render hook. */
public abstract class FxaaFrame {
    private static boolean worldDrawn;

    FxaaFrame() {}

    /** Set by the hooks: false before a frame is drawn, true once the game draws the world in it. */
    public static void setWorldDrawn(boolean drawn) {
        worldDrawn = drawn;
    }

    /** Whether this frame draws the world. */
    static boolean worldDrawn(GameRenderer renderer) {
        return worldDrawn;
    }
}
