package io.github.hiveko.presentationtweaks.skyfade;

import java.util.function.Supplier;

import com.mojang.blaze3d.pipeline.RenderTarget;

/** Render-thread routing for versions where clouds use a separate frame graph target. */
public final class CloudTarget {
    private static final long RECENT_NANOS = 1_000_000_000L;
    private static RenderTarget picture;
    private static long gameDrewAt;

    private CloudTarget() {}

    static void draw(RenderTarget target, Runnable clouds) {
        RenderTarget previous = picture;
        picture = target;
        try {
            clouds.run();
        } finally {
            picture = previous;
        }
    }

    /** The early pass owns only its picture. The game's cloud handle may not be allocated yet. */
    public static RenderTarget select(Supplier<RenderTarget> original) {
        if (picture != null) return picture;
        RenderTarget game = original.get();
        gameDrewAt = System.nanoTime();
        return game;
    }

    static boolean recent() {
        return gameDrewAt != 0 && System.nanoTime() - gameDrewAt <= RECENT_NANOS;
    }
}
