package io.github.hiveko.presentationtweaks.skyfade;

import com.mojang.blaze3d.pipeline.RenderTarget;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.mockito.Mockito.mock;

class CloudTargetTest {
    @Test
    void earlyPassNeverResolvesTheLaterGameHandle() {
        var picture = mock(RenderTarget.class);
        CloudTarget.draw(picture, () -> assertSame(picture,
                CloudTarget.select(() -> fail("Game clouds have not been allocated"))));
        var game = mock(RenderTarget.class);
        assertSame(game, CloudTarget.select(() -> game));
        assertTrue(CloudTarget.recent());
    }

    @Test
    void aFailedDrawRestoresTheGamesOwnChoiceEvenWhenNull() {
        var picture = mock(RenderTarget.class);
        Runnable broken = () -> { throw new IllegalStateException(); };
        assertThrows(IllegalStateException.class, () -> CloudTarget.draw(picture, broken));
        assertNull(CloudTarget.select(() -> null));
    }
}
