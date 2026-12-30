package com.qb20nh.cbbg;

/** Stands in for cbbg between two frames, when CbbgLastStepMixin makes {@link #isEnabled()} answer "no". */
public final class CbbgClient {
    public enum Mode { ENABLED, DISABLED, DEMO }

    private CbbgClient() {}

    /** No mode is available outside a test's scoped mock. */
    public static Mode getEffectiveMode() {
        return null;
    }

    public static boolean isEnabled() {
        return false;
    }
}
