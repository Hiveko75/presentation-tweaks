package io.github.hiveko.presentationtweaks.skyfade;

import java.util.function.Supplier;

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
    private static final Supplier<RenderTarget> UNALLOCATED = () -> fail("Game clouds have not been allocated");
    private final CloudTarget routing = new CloudTarget();

    @Test
    void earlyPassNeverResolvesTheLaterGameHandle() {
        var picture = mock(RenderTarget.class);
        routing.draw(picture, () -> assertSame(picture, routing.select(UNALLOCATED)));
        assertFalse(routing.recent());
        var game = mock(RenderTarget.class);
        assertSame(game, routing.select(() -> game));
        assertTrue(routing.recent());
    }

    @Test
    void nestedDrawRestoresTheOuterTargetBeforeReturningToTheGame() {
        var outer = mock(RenderTarget.class);
        var inner = mock(RenderTarget.class);
        var game = mock(RenderTarget.class);

        routing.draw(outer, () -> {
            assertSame(outer, routing.select(UNALLOCATED));
            routing.draw(inner, () -> assertSame(inner, routing.select(UNALLOCATED)));
            assertSame(outer, routing.select(UNALLOCATED));
        });
        assertSame(game, routing.select(() -> game));
    }

    @Test
    void failedInnerDrawRestoresTheOuterTargetWhileItIsStillDrawing() {
        var outer = mock(RenderTarget.class);
        var inner = mock(RenderTarget.class);
        var game = mock(RenderTarget.class);
        var failure = new IllegalStateException();
        Runnable broken = () -> {
            assertSame(inner, routing.select(UNALLOCATED));
            throw failure;
        };

        routing.draw(outer, () -> {
            var thrown = assertThrows(IllegalStateException.class, () -> routing.draw(inner, broken));
            assertSame(failure, thrown);
            assertSame(outer, routing.select(UNALLOCATED));
        });
        assertSame(game, routing.select(() -> game));
    }

    @Test
    void aFailedDrawRestoresTheGamesOwnChoiceEvenWhenNull() {
        var picture = mock(RenderTarget.class);
        Runnable broken = () -> { throw new IllegalStateException(); };
        assertThrows(IllegalStateException.class, () -> routing.draw(picture, broken));
        assertNull(routing.select(() -> null));
    }
}
