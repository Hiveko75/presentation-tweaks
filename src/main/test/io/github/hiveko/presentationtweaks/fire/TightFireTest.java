package io.github.hiveko.presentationtweaks.fire;

import java.util.stream.IntStream;
import net.fabricmc.loader.api.FabricLoader;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

class TightFireTest {
    @Test
    void skipsLoaderLookupWhenTheOffsetAlreadyReceivesTheWorld() {
        try (var fabric = mockStatic(FabricLoader.class)) {
            assertEquals(TightFire.Hook.NONE, TightFire.Hook.forRenderer(false));
            fabric.verifyNoInteractions();
            var loader = mock(FabricLoader.class);
            fabric.when(FabricLoader::getInstance).thenReturn(loader);
            when(loader.isModLoaded("sodium")).thenReturn(false, true);
            assertEquals(TightFire.Hook.GAME, TightFire.Hook.forRenderer(true));
            assertEquals(TightFire.Hook.SODIUM, TightFire.Hook.forRenderer(true));
        }
    }

    @Test
    void workerReportsKeepTheOutlineAtGameHeightWhenTheWorldIsUnavailable() {
        try (var fabric = mockStatic(FabricLoader.class)) {
            var loader = mock(FabricLoader.class);
            when(loader.isModLoaded("sodium")).thenReturn(true);
            fabric.when(FabricLoader::getInstance).thenReturn(loader);
            assertTrue(TightFire.chunksKeepGameHeight());
            IntStream.range(0, 64).parallel().forEach(i -> TightFire.chunkBuilderAnswered());
            assertFalse(TightFire.chunksKeepGameHeight());
            TightFire.chunkBuilderHasNoWorld("test");
            TightFire.chunkBuilderAnswered();
            assertTrue(TightFire.chunksKeepGameHeight());
        }
    }
}
