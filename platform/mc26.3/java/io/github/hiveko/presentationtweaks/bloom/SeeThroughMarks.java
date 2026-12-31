package io.github.hiveko.presentationtweaks.bloom;

import net.minecraft.client.Minecraft;

/** Improved Transparency on this version: bloom pauses while it is on. 26.4 has a class of its own for it. */
public final class SeeThroughMarks {
    private SeeThroughMarks() {}

    /** Whether bloom stays off because of the option or the renderer's own state. */
    public static boolean pausesBloom(Minecraft mc) {
        return mc.options != null && mc.options.improvedTransparency().get()
                || mc.gameRenderer != null && mc.gameRenderer.useImprovedTransparency();
    }

    public static void beginFrame() {
        // no mark is ever kept for later here
    }

    public static void reloaded() {
        // nothing of this version's own to try again
    }
}
