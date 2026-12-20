package io.github.hiveko.presentationtweaks.msaa;

import io.github.hiveko.presentationtweaks.TweaksSettings;
import io.github.hiveko.presentationtweaks.fxaa.ShaderPacks;

import java.util.Locale;

/**
 * The {@code msaa} setting: multisample anti-aliasing of the world, off or with 2, 4 or 8 samples per pixel.
 *
 * <p>Experimental and only on Minecraft 26.4 with the Vulkan graphics API so far. There is no button for it yet: it
 * is read from the settings file ({@code msaa=4}), and because its hooks sit deep in the game's Vulkan code they are
 * put in only when the game starts with the setting on. So switching it on needs a restart, and with it off (the
 * default) nothing of it is in the game.
 */
public final class Msaa {
    public static final String KEY = "msaa";

    private Msaa() {}

    /** What the settings file asks for: 0 (off), 2, 4 or 8. Safe to call before the game's classes exist. */
    public static int requested() {
        String v = TweaksSettings.get(KEY, "off").trim().toLowerCase(Locale.ROOT);
        if (v.endsWith("x")) v = v.substring(0, v.length() - 1);
        return switch (v) {
            case "2" -> 2;
            case "4", "true", "on" -> 4;
            case "8" -> 8;
            default -> 0;
        };
    }

    /** The sample count for this frame: 0 while a shader pack is in use, which draws the world its own way. */
    public static int samplesToDraw() {
        int samples = requested();
        return samples > 1 && ShaderPacks.inUse() ? 0 : samples;
    }
}
