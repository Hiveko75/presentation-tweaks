package io.github.hiveko.presentationtweaks.bloom;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mockStatic;

import com.qb20nh.cbbg.CbbgClient;
import org.junit.jupiter.api.Test;

class BloomTerrainChecksTest {
    @Test
    void theSkippedLastStepDoesNotCountAsCbbgBeingOff() {
        assertFalse(CbbgClient.isEnabled());
        try (var cbbg = mockStatic(CbbgClient.class)) {
            cbbg.when(CbbgClient::getEffectiveMode).thenReturn(CbbgClient.Mode.DISABLED);
            assertFalse(BloomTerrainChecks.cbbgOn());
            cbbg.when(CbbgClient::getEffectiveMode).thenReturn(CbbgClient.Mode.DEMO);
            assertTrue(BloomTerrainChecks.cbbgOn());
            cbbg.when(CbbgClient::getEffectiveMode).thenReturn(CbbgClient.Mode.ENABLED);
            assertTrue(BloomTerrainChecks.cbbgOn());
        }
        assertFalse(BloomTerrainChecks.cbbgOn());
    }
}
