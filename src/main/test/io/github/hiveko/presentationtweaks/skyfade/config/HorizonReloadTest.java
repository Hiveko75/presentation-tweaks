package io.github.hiveko.presentationtweaks.skyfade.config;

import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HorizonReloadTest {
    private final HorizonReload.Reloads reloads = new HorizonReload.Reloads();
    private HorizonReload.Inputs current = settings(8);

    private static HorizonReload.Inputs settings(int width) {
        return new HorizonReload.Inputs(true, width, false, false, false);
    }

    private void edit(int width) {
        var before = HorizonReload.beforeEdit(current);
        current = settings(width);
        reloads.applied(before, current);
    }

    private CompletableFuture<Void> request() {
        var result = new CompletableFuture<Void>();
        reloads.requested(result, Runnable::run, () -> current);
        return result;
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void bothFailuresRestoreTheEditInEitherOrder(boolean firstFailsFirst) {
        edit(16);
        var first = request();
        var second = request();
        assertFalse(reloads.needed());
        (firstFailsFirst ? first : second).cancel(false);
        assertFalse(reloads.needed());
        (firstFailsFirst ? second : first).completeExceptionally(new IllegalStateException());
        assertTrue(reloads.needed());
        request().complete(null);
        assertFalse(reloads.needed());
    }

    @Test
    void newerSuccessCoversTheOlderFailureButNotLaterEdits() {
        edit(16);
        var older = request();
        edit(24);
        var newer = request();
        edit(32);
        newer.complete(null);
        older.cancel(false);
        assertTrue(reloads.needed());
        edit(24);
        assertFalse(reloads.needed());
    }

    @Test
    void laterSuccessClearsAnEarlierReloadThatNeverCompletes() {
        edit(16);
        var abandoned = request();
        assertFalse(reloads.needed());

        edit(24);
        assertTrue(reloads.needed());
        request().complete(null);
        assertFalse(abandoned.isDone());
        assertFalse(reloads.needed());

        // An unrelated reload must no longer schedule work for the abandoned attempt.
        var callbacks = new ArrayList<Runnable>();
        reloads.requested(CompletableFuture.completedFuture(null), callbacks::add, () -> current);
        assertTrue(callbacks.isEmpty());

        edit(32);
        assertTrue(reloads.needed());
        edit(24);
        assertFalse(reloads.needed());
    }

    @Test
    void firstSuccessDoesNotCoverTheSecondEdit() {
        edit(16);
        var first = request();
        edit(24);
        var second = request();
        first.complete(null);
        second.cancel(false);
        assertTrue(reloads.needed());
        edit(16);
        assertFalse(reloads.needed());
    }

    @Test
    void anUndoAfterTwoFailedEditsUsesTheOriginalSettings() {
        edit(16);
        var first = request();
        edit(24);
        var second = request();
        first.cancel(false);
        second.cancel(false);
        edit(16);
        assertTrue(reloads.needed());
        edit(8);
        assertFalse(reloads.needed());
    }

    @Test
    void undoDuringOrAfterShaderPreparationStillNeedsAReload() {
        edit(16);
        HorizonReload.trackTerrainSource("shader", source -> {
            edit(8);
            assertTrue(reloads.needed());
            return source;
        });
        edit(8);
        assertTrue(reloads.needed());
    }

    @Test
    void noChangeAndUnrelatedReloadNeedNoRetry() {
        edit(8);
        request().cancel(false);
        assertFalse(reloads.needed());
    }
}
