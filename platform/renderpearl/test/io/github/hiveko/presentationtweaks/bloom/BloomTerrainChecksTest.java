package io.github.hiveko.presentationtweaks.bloom;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.qb20nh.cbbg.CbbgClient;
import org.junit.jupiter.api.Test;

class BloomTerrainChecksTest {
    @Test
    void theSkippedLastStepDoesNotCountAsCbbgBeingOff() {
        assertFalse(CbbgClient.isEnabled());
        CbbgClient.mode = CbbgClient.Mode.ENABLED;
        assertTrue(BloomTerrainChecks.cbbgOn());
        CbbgClient.mode = CbbgClient.Mode.DEMO;
        assertTrue(BloomTerrainChecks.cbbgOn());
        CbbgClient.mode = CbbgClient.Mode.DISABLED;
        assertFalse(BloomTerrainChecks.cbbgOn());
        CbbgClient.mode = null;
        assertFalse(BloomTerrainChecks.cbbgOn());
    }
}
