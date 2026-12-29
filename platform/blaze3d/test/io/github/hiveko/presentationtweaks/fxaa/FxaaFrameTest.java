package io.github.hiveko.presentationtweaks.fxaa;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.mojang.blaze3d.pipeline.TextureTarget;
import org.junit.jupiter.api.Test;

class FxaaFrameTest {
    @Test
    void olderRenderersKeepOrdinaryFxaaWhenBloomIsUnavailable() {
        var pass = new BloomPass();
        pass.beginFrame();
        assertFalse(pass.preload(null));
        assertFalse(pass.active());
        assertNull(pass.chain());
        assertNull(pass.cleanUpChain());
        pass.importTargets(null, null);
        pass.configure(null, Fxaa.HIGH);
        pass.finish();
        pass.fail(new IllegalStateException());
        pass.retry();
        pass.reloaded();
        pass.release();
        assertFalse(pass.active());
    }

    @Test
    void resetsWorldStateAndCreatesAColourOnlyResult() {
        FxaaFrame.setWorldDrawn(false);
        assertFalse(FxaaGame.worldDrawn(null));
        FxaaFrame.setWorldDrawn(true);
        assertTrue(FxaaGame.worldDrawn(null));
        FxaaFrame.setWorldDrawn(false);
        assertFalse(FxaaGame.worldDrawn(null));
        try (var created = mockConstruction(TextureTarget.class, (target, call) -> {
            assertEquals("AA", call.arguments().get(0));
            assertEquals(801, call.arguments().get(1));
            assertEquals(461, call.arguments().get(2));
            assertEquals(false, call.arguments().get(3));
        })) {
            var result = FxaaGame.newResultTarget("AA", 801, 461);
            assertSame(result, created.constructed().getFirst());
        }
    }
}
