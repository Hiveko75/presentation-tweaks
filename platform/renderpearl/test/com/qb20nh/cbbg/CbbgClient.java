package com.qb20nh.cbbg;

/** Stands in for cbbg between two frames, when CbbgLastStepMixin makes {@link #isEnabled()} answer "no". */
public final class CbbgClient {
    public enum Mode { ENABLED, DISABLED, DEMO }

    public static Mode mode;

    private CbbgClient() {}

    public static Mode getEffectiveMode() {
        return mode;
    }

    public static boolean isEnabled() {
        return false;
    }
}
