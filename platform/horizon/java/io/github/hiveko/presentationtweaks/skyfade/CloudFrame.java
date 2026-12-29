package io.github.hiveko.presentationtweaks.skyfade;

import io.github.hiveko.presentationtweaks.skyfade.config.SkyFadeConfig;

/** Track the normal game draw independently of the early cloud copy. Render thread only. */
final class CloudFrame {
    private static final long RECENT_NANOS = 1_000_000_000L;
    private boolean drawing;
    private boolean drawn;
    private boolean failed;
    private long gameDrewAt;

    void newFrame() { drawn = false; }
    void beginCopy() { drawing = true; }
    void endCopy() { drawing = false; }
    void completed() { drawn = true; }
    boolean drawn() { return drawn; }
    boolean failed() { return failed; }

    void gameDrew() {
        if (!drawing) gameDrewAt = System.nanoTime();
    }

    boolean recent() {
        return gameDrewAt != 0 && System.nanoTime() - gameDrewAt <= RECENT_NANOS;
    }

    boolean wanted() {
        return !failed && SkyFadeConfig.cloudsSmoothActive() && SkyFade.skyReady();
    }

    void fail(RuntimeException cause) {
        drawn = false;
        if (!failed) {
            failed = true;
            SkyFade.LOGGER.error("Could not draw the clouds for Sky Fade's smooth cloud fade. Using the pattern instead", cause);
        }
    }
}
