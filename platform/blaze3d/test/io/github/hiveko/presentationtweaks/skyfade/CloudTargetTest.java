package io.github.hiveko.presentationtweaks.skyfade;

import com.mojang.blaze3d.pipeline.RenderTarget;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.mockito.Mockito.mock;

class CloudTargetTest {
    private final CloudTarget routing = new CloudTarget();

    @Test
    void earlyPassNeverResolvesTheLaterGameHandle() {
        var picture = mock(RenderTarget.class);
        routing.draw(picture, () -> assertSame(picture,
                routing.select(() -> fail("Game clouds have not been allocated"))));
        assertFalse(routing.recent());
        var game = mock(RenderTarget.class);
        assertSame(game, routing.select(() -> game));
        assertTrue(routing.recent());
    }

    @Test
    void aFailedDrawRestoresTheGamesOwnChoiceEvenWhenNull() {
        var picture = mock(RenderTarget.class);
        Runnable broken = () -> { throw new IllegalStateException(); };
        assertThrows(IllegalStateException.class, () -> routing.draw(picture, broken));
        assertNull(routing.select(() -> null));
    }
}
