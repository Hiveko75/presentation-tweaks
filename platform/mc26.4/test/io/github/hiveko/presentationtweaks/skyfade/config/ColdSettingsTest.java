package io.github.hiveko.presentationtweaks.skyfade.config;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.github.hiveko.presentationtweaks.Tweaks;
import io.github.hiveko.presentationtweaks.TweaksSettings;
import io.github.hiveko.presentationtweaks.skyfade.SkyFade;
import java.lang.invoke.MethodHandles;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import net.fabricmc.loader.api.FabricLoader;
import org.junit.jupiter.api.Test;

class ColdSettingsTest {
    @Test
    void firstAccessReadsSettingsOnceAndDisabledFadeDoesNotErasePreferences() throws Exception {
        var loader = mock(FabricLoader.class);
        var owner = SkyFadeConfig.class;
        var width = MethodHandles.privateLookupIn(owner, MethodHandles.lookup())
                .findStaticVarHandle(owner, "fadeWidth", int.class);
        var reloads = new AtomicInteger();
        try (var fabric = mockStatic(FabricLoader.class)) {
            fabric.when(FabricLoader::getInstance).thenReturn(loader);
            try (var tweaks = mockStatic(Tweaks.class); var data = mockStatic(TweaksSettings.class);
                 var sky = mockStatic(SkyFade.class)) {
                tweaks.when(Tweaks::reload).thenAnswer(call -> {
                    reloads.incrementAndGet();
                    width.setVolatile(8);
                    return null;
                });
                List<Runnable> accesses = List.of(SkyFadeConfig::fadeWidth, SkyFadeConfig::horizonCover,
                        () -> SkyFadeConfig.setHorizonCover(true), SkyFadeConfig::thickFogBlend,
                        () -> SkyFadeConfig.setThickFogBlend(true), SkyFadeConfig::voxyKeepTerrain,
                        SkyFadeConfig::voxyKeepTerrainSet, () -> SkyFadeConfig.setVoxyKeepTerrain(true),
                        SkyFadeConfig::voxyPause, () -> SkyFadeConfig.setVoxyPause(SkyFadeConfig.VOXY_PAUSE_NEVER),
                        SkyFadeConfig::sodiumFogOcclusionOff, SkyFadeConfig::sodiumFogOcclusionOffSet,
                        () -> SkyFadeConfig.setSodiumFogOcclusionOff(true), SkyFadeConfig::dhBiomeFog,
                        SkyFadeConfig::dhBiomeFogSet, () -> SkyFadeConfig.setDhBiomeFog(true),
                        SkyFadeConfig::dhBiomeFogMax, () -> SkyFadeConfig.setDhBiomeFogMax(0.5f),
                        SkyFadeConfig::cloudsThroughFade, SkyFadeConfig::cloudsMode, () -> SkyFadeConfig.setCloudsMode(0));
                for (Runnable access : accesses) {
                    int before = reloads.get();
                    width.setVolatile(-1);
                    access.run();
                    access.run();
                    assertEquals(before + 1, reloads.get());
                }
                assertTrue(SkyFadeConfig.voxyKeepTerrainSet());
                assertTrue(SkyFadeConfig.sodiumFogOcclusionOffSet());
                assertTrue(SkyFadeConfig.dhBiomeFogSet());
                assertFalse(SkyFadeConfig.voxyKeepTerrain());
                assertFalse(SkyFadeConfig.sodiumFogOcclusionOff());
                assertFalse(SkyFadeConfig.dhBiomeFog());
                tweaks.when(Tweaks::skyFade).thenReturn(true);
                assertTrue(SkyFadeConfig.voxyKeepTerrain());
                assertTrue(SkyFadeConfig.sodiumFogOcclusionOff());
                assertTrue(SkyFadeConfig.dhBiomeFog());
                SkyFadeConfig.setCloudsThroughFade(true);
                assertEquals(SkyFadeConfig.CLOUDS_PATTERN, SkyFadeConfig.cloudsMode());
                sky.when(SkyFade::cloudPicture).thenReturn(true);
                sky.when(SkyFade::skyExtras).thenReturn(true);
                SkyFadeConfig.setCloudsThroughFade(true);
                assertTrue(SkyFadeConfig.cloudsSmoothActive());
                SkyFadeConfig.setCloudsThroughFade(false);
                assertFalse(SkyFadeConfig.cloudsThroughFadeActive());
            }
        }
    }
}
