package io.github.hiveko.presentationtweaks.skyfade.config;

import java.util.concurrent.CompletableFuture;

import io.github.hiveko.presentationtweaks.Tweaks;
import io.github.hiveko.presentationtweaks.skyfade.SkyFade;
import net.minecraft.client.Minecraft;

/** Client thread only. A forced screen replacement can defer a reload across several settings visits. */
public final class HorizonReload {
    private HorizonReload() {}

    record Inputs(boolean enabled, int width, boolean blend, boolean clouds, boolean smooth) {}

    private static Inputs pendingFrom;
    private static long request;

    static Inputs inputs() {
        if (SkyFade.vanillaFog()) {
            // 26.4 reads width each frame. With the fade off VanillaFogAddon leaves the shader untouched.
            boolean on = Tweaks.skyFade();
            return new Inputs(on, 0, false, on && SkyFadeConfig.cloudsThroughFadeActive(), false);
        }
        // Earlier shaders keep these options compiled in even when the fade is switched off.
        return new Inputs(true, SkyFadeConfig.fadeWidth(), SkyFadeConfig.thickFogBlendActive(),
                SkyFadeConfig.cloudsThroughFadeActive(), SkyFadeConfig.cloudsSmoothActive());
    }

    static void applied(Inputs before) {
        // An undo must match the state before the first deferred edit, not just the previous visit.
        Inputs baseline = pendingFrom == null ? before : pendingFrom;
        pendingFrom = baseline.equals(inputs()) ? null : baseline;
    }

    static boolean pending() {
        return pendingFrom != null;
    }

    /** A manual reload covers the same changes. Later edits must still get their own reload. */
    public static void requested(CompletableFuture<Void> reload) {
        long id = ++request;
        Inputs baseline = pendingFrom;
        if (baseline == null) return;
        pendingFrom = null;
        reload.whenComplete((ignored, failure) -> {
            if (failure != null) Minecraft.getInstance().execute(() -> {
                if (request == id) pendingFrom = baseline.equals(inputs()) ? null : baseline;
            });
        });
    }
}
