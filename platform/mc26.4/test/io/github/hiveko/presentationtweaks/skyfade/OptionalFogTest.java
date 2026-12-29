package io.github.hiveko.presentationtweaks.skyfade;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.beash.atmospherics.AtmosphericsClient;
import io.github.hiveko.presentationtweaks.Tweaks;
import io.github.hiveko.presentationtweaks.fxaa.ShaderPacks;
import io.github.hiveko.presentationtweaks.skyfade.config.SkyFadeConfig;
import me.cortex.voxy.client.config.VoxyConfig;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import org.junit.jupiter.api.Test;

class OptionalFogTest {
    @Test
    void followsLiveOverridesAndHandlesMissingSettingsConservatively() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var loader = mock(FabricLoader.class);
        var mc = mock(Minecraft.class);
        when(loader.isModLoaded("voxy")).thenReturn(true);
        var config = VoxyConfig.CONFIG;
        try (var fabric = mockStatic(FabricLoader.class); var client = mockStatic(Minecraft.class)) {
            fabric.when(FabricLoader::getInstance).thenReturn(loader);
            client.when(Minecraft::getInstance).thenReturn(mc);
            try (var settings = mockStatic(Tweaks.class); var options = mockStatic(SkyFadeConfig.class);
                 var packs = mockStatic(ShaderPacks.class); var sodium = mockStatic(SodiumCheck.class);
                 var sky = mockStatic(SkyFade.class, CALLS_REAL_METHODS)) {
                settings.when(Tweaks::skyFade).thenReturn(true);
                assertFalse(SkyFade.dhFog());
                sky.when(SkyFade::vanillaFog).thenReturn(false);
                sodium.when(SodiumCheck::sodium).thenReturn(true);
                SkyFade.start();
                SkyFade.switched();
                verify(mc, never()).reloadResourcePacks();
                config.rendering(true);
                assertFalse(SkyFade.active());
                assertTrue(SkyFade.voxyNeedsChunks());
                mc.level = mock(ClientLevel.class);
                SkyFade.invalidatePause();
                assertFalse(SkyFade.skyReady());
                when(loader.isModLoaded("atmospherics")).thenReturn(true);
                when(loader.isModLoaded("distanthorizons")).thenReturn(true);
                sky.when(SkyFade::dhFog).thenReturn(true);
                sodium.when(SodiumCheck::matches).thenReturn(true);
                SkyFade.start();
                config.rendering(false);
                SkyFade.invalidatePause();
                assertTrue(SkyFade.active());
                assertFalse(SkyFade.voxyNeedsChunks());
                assertTrue(SkyFade.atmospherics());
                AtmosphericsClient.enabled(false);
                SkyFade.invalidatePause();
                assertFalse(SkyFade.atmospherics());
                AtmosphericsClient.enabled(true);
                config.rendering(null);
                SkyFade.invalidatePause();
                assertTrue(SkyFade.atmospherics());
                assertTrue(SkyFade.voxyNeedsChunks());
                assertFalse(SkyFade.active());
                packs.when(ShaderPacks::inUse).thenReturn(true);
                SkyFade.invalidatePause();
                assertTrue(SkyFade.shaderPack());
                SkyFade.voxyHookRan();
                SkyFade.voxyHookRan();
            }
        }
    }
}
