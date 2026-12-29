package com.beash.atmospherics;

public final class AtmosphericsClient {
    public static final class Config {
        public final boolean masterEnabled;

        private Config(boolean enabled) {
            masterEnabled = enabled;
        }
    }

    private static Boolean master;

    private AtmosphericsClient() {}

    public static void enabled(Boolean value) {
        master = value;
    }

    public static Config getConfig() {
        return master == null ? null : new Config(master);
    }
}
