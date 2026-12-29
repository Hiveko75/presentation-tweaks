package io.github.hiveko.presentationtweaks.fxaa;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import net.fabricmc.loader.api.FabricLoader;
import net.irisshaders.iris.api.v0.IrisApi;
import org.junit.jupiter.api.Test;

class ShaderPackTest {
    @Test
    void checksLiveIrisSettingsAndPausesIfTheProviderBreaks() {
        var loader = mock(FabricLoader.class);
        when(loader.isModLoaded("iris")).thenReturn(true);
        var iris = IrisApi.getInstance();
        try (var fabric = mockStatic(FabricLoader.class)) {
            fabric.when(FabricLoader::getInstance).thenReturn(loader);
            iris.setActive(false);
            assertFalse(ShaderPacks.inUse());
            iris.setActive(true);
            assertTrue(ShaderPacks.inUse());
            iris.setActive(false);
            assertFalse(ShaderPacks.inUse());
            iris.setActive(null);
            assertTrue(ShaderPacks.inUse());
            iris.setActive(false);
            assertTrue(ShaderPacks.inUse());
        }
    }
}
