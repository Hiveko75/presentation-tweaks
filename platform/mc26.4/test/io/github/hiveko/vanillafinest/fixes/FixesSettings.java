package io.github.hiveko.vanillafinest.fixes;

import java.util.Map;

/** Reflective legacy opt-outs, kept separate from the current policy entrypoint. */
public final class FixesSettings {
    private static Map<String, String> values = Map.of();

    private FixesSettings() {}

    public static void load(Map<String, String> options) {
        values = Map.copyOf(options);
    }

    public static String get(String key, String fallback) {
        return values.getOrDefault(key, fallback);
    }
}
