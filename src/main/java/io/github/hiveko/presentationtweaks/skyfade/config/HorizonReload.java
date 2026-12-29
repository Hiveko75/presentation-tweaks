package io.github.hiveko.presentationtweaks.skyfade.config;

import java.util.concurrent.CompletableFuture;
import java.util.function.UnaryOperator;

import io.github.hiveko.presentationtweaks.Tweaks;
import io.github.hiveko.presentationtweaks.skyfade.SkyFade;
import net.minecraft.client.Minecraft;

/** A forced screen replacement can defer a reload across several settings visits. */
public final class HorizonReload {
    private HorizonReload() {}

    record Inputs(boolean enabled, int width, boolean blend, boolean clouds, boolean smooth) {}

    record Baseline(Inputs inputs, long patches) {}

    // Only the client thread changes the pending reload. Terrain source preparation can run on workers.
    private static Baseline pendingFrom;
    private static long request;
    private static long completed;
    private static int active;

    /**
     * Source preparation is the last point we see before compilation. Count it even if the driver later
     * rejects the shader. Never hold the monitor while reading settings or changing shader source.
     */
    public static String trackTerrainSource(String source, UnaryOperator<String> patch) {
        synchronized (HorizonReload.class) {
            active++;
        }
        try {
            return patch.apply(source);
        } finally {
            synchronized (HorizonReload.class) {
                active--;
                completed++;
            }
        }
    }

    private static Inputs inputs() {
        if (SkyFade.vanillaFog()) {
            // 26.4 reads width each frame. With the fade off VanillaFogAddon leaves the shader untouched.
            boolean on = Tweaks.skyFade();
            return new Inputs(on, 0, false, on && SkyFadeConfig.cloudsThroughFadeActive(), false);
        }
        // Earlier shaders keep these options compiled in even when the fade is switched off.
        return new Inputs(true, SkyFadeConfig.fadeWidth(), SkyFadeConfig.thickFogBlendActive(),
                SkyFadeConfig.cloudsThroughFadeActive(), SkyFadeConfig.cloudsSmoothActive());
    }

    static Baseline beforeEdit() {
        Inputs before = inputs();
        synchronized (HorizonReload.class) {
            return new Baseline(before, completed);
        }
    }

    static void applied(Baseline before) {
        Inputs now = inputs();
        if (pendingFrom == null && before.inputs().equals(now)) return;
        updatePending(pendingFrom == null ? before : pendingFrom, now);
    }

    private static synchronized void updatePending(Baseline baseline, Inputs now) {
        // A renderer rebuild or a first-use variant may have picked up an intermediate setting.
        // Keep the first baseline through repeated apply calls, including a patch spanning the undo.
        boolean safeUndo = baseline.inputs().equals(now) && active == 0 && completed == baseline.patches();
        pendingFrom = safeUndo ? null : baseline;
    }

    static boolean pending() {
        return pendingFrom != null;
    }

    /** A manual reload covers the same changes. Later edits must still get their own reload. */
    public static void requested(CompletableFuture<Void> reload) {
        long id = ++request;
        Baseline baseline = pendingFrom;
        if (baseline == null) return;
        pendingFrom = null;
        reload.whenComplete((ignored, failure) -> {
            if (failure != null) Minecraft.getInstance().execute(() -> {
                if (request == id) updatePending(baseline, inputs());
            });
        });
    }
}
