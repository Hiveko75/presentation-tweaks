package me.cortex.voxy.client.config;

/** Test the public shape that Sky Fade reads without linking to Voxy. */
public final class VoxyConfig {
    public static final VoxyConfig CONFIG = new VoxyConfig();
    private Boolean rendering;

    private VoxyConfig() {}

    public void rendering(Boolean value) {
        rendering = value;
    }

    public boolean isRenderingEnabled() {
        if (rendering == null) throw new IllegalStateException("settings unavailable");
        return rendering;
    }
}
