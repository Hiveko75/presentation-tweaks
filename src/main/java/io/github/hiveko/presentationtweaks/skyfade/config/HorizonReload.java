package io.github.hiveko.presentationtweaks.skyfade.config;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Executor;
import java.util.function.Supplier;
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
    private static final Reloads RELOADS = new Reloads();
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
        return beforeEdit(inputs());
    }

    static synchronized Baseline beforeEdit(Inputs before) {
        return new Baseline(before, completed);
    }

    static void applied(Baseline before) {
        RELOADS.applied(before, inputs());
    }

    static boolean pending() {
        return RELOADS.needed();
    }

    /** A manual reload covers the same changes. Later edits must still get their own reload. */
    public static void requested(CompletableFuture<Void> reload) {
        RELOADS.requested(reload, Minecraft.getInstance(), HorizonReload::inputs);
    }

    // Only the client thread edits this list. Each request can cover every earlier unconfirmed edit.
    static final class Reloads {
        private final List<Attempt> attempts = new ArrayList<>();
        private Baseline pendingFrom;

        private static final class Attempt {
            private Baseline before;

            Attempt(Baseline before) {
                this.before = before;
            }
        }

        boolean needed() {
            return pendingFrom != null;
        }

        void applied(Baseline before, Inputs now) {
            if (pendingFrom == null && before.inputs().equals(now)) return;
            updatePending(pendingFrom == null ? before : pendingFrom, now);
        }

        private void updatePending(Baseline baseline, Inputs now) {
            // A shader may have picked up an intermediate setting, even during an undo.
            synchronized (HorizonReload.class) {
                boolean safeUndo = baseline.inputs().equals(now) && active == 0 && completed == baseline.patches();
                pendingFrom = safeUndo ? null : baseline;
            }
        }

        void requested(CompletionStage<Void> reload, Executor client, Supplier<Inputs> current) {
            if (pendingFrom == null && attempts.isEmpty()) return;
            Attempt attempt = new Attempt(pendingFrom);
            attempts.add(attempt);
            pendingFrom = null;
            reload.handleAsync((ignored, failure) -> {
                finish(attempt, failure == null, current);
                return null;
            }, client).exceptionally(error -> {
                SkyFade.LOGGER.error("Could not update the Sky Fade reload state", error);
                return null;
            });
        }

        private void finish(Attempt attempt, boolean success, Supplier<Inputs> current) {
            int index = attempts.indexOf(attempt);
            if (index < 0) return; // A later reload already succeeded.
            if (success) {
                attempts.subList(0, index + 1).clear();
                return;
            }
            attempts.remove(index);
            if (attempt.before == null) return;
            // Pass the oldest baseline to the next covering request, even if it had no edits of its own.
            if (index < attempts.size()) attempts.get(index).before = attempt.before;
            else updatePending(attempt.before, current.get());
        }
    }
}
