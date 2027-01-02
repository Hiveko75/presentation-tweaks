package io.github.hiveko.presentationtweaks.skyfade;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.github.hiveko.presentationtweaks.Tweaks;
import io.github.hiveko.presentationtweaks.fxaa.ShaderPacks;
import io.github.hiveko.presentationtweaks.skyfade.config.SkyFadeConfig;
import java.lang.invoke.MethodHandles;
import java.util.List;
import java.util.Optional;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class SkyPolicyTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void horizonTransitionUsesElapsedTimeAndResetsBetweenWorlds() {
        var state = new CoverState();
        state.cover(40, 20, 0);
        state.cover(-1, -8, 0);
        assertEquals(40, state.coverStart);
        assertEquals(20, state.coverEnd);
        state.cover(-1, -8, 0.35f);
        assertEquals(-1 + 41 * Math.exp(-1), state.coverStart, 0.0001);
        assertEquals(-8 + 28 * Math.exp(-1), state.coverEnd, 0.0001);
        state.cover(15, 10, 6);
        assertEquals(15, state.coverStart);
        assertEquals(10, state.coverEnd);
        state.reset();
        state.cover(-1, -8, 0);
        assertEquals(-1, state.coverStart);
        assertEquals(-8, state.coverEnd);
    }

    @Test
    void sodiumVersionsGuardTerrainButNotTheIndependentHooks() throws Exception {
        var loader = mock(FabricLoader.class);
        var plugin = new SkyFadeMixinPlugin();
        try (var fabric = mockStatic(FabricLoader.class)) {
            fabric.when(FabricLoader::getInstance).thenReturn(loader);
            SkyFade.start();
            assertFalse(plugin.shouldApplyMixin("", "sky.SkyRendererMixin"));
            when(loader.isModLoaded("sodium")).thenReturn(true);
            assertFalse(SodiumCheck.matches());
            SkyFade.start();
            for (String hook : List.of("HorizonReload", "FogOcclusion", "SkyRenderer", "SkyEnd", "FogRenderer",
                    "AtmosphericFog", "VoxyFogCutoff")) {
                assertTrue(plugin.shouldApplyMixin("", "sky." + hook + "Mixin"));
            }
            when(loader.isModLoaded("atmospherics")).thenReturn(true);
            assertFalse(plugin.shouldApplyMixin("", "sky.VoxyFogCutoffMixin"));
            assertFalse(plugin.shouldApplyMixin("", "sky.TerrainMixin"));
            var lookup = MethodHandles.privateLookupIn(SodiumCheck.class, MethodHandles.lookup());
            var expected = lookup.findStaticVarHandle(SodiumCheck.class, "expected", String.class);
            String original = SodiumCheck.expected();
            try {
                var sodium = mock(ModContainer.class, RETURNS_DEEP_STUBS);
                when(sodium.getMetadata().getVersion().getFriendlyString()).thenReturn("0.9.3-beta.1+mc26.4");
                when(loader.getModContainer("sodium")).thenReturn(Optional.of(sodium));
                expected.set("0.9.2, 0.9.3-beta.1");
                assertTrue(plugin.shouldApplyMixin("", "sky.TerrainMixin"));
                SkyFade.start();
                when(loader.isModLoaded("sky-fade")).thenReturn(true);
                assertFalse(plugin.shouldApplyMixin("", "sky.SkyRendererMixin"));
                SkyFade.start();
            } finally {
                expected.set(original);
            }
        }
    }

    @Test
    void pausesTheFadeWithoutLosingThePreferenceOrHidingDistantChunks() {
        var loader = mock(FabricLoader.class);
        var mc = mock(Minecraft.class);
        try (var fabric = mockStatic(FabricLoader.class)) {
            fabric.when(FabricLoader::getInstance).thenReturn(loader);
            try (var client = mockStatic(Minecraft.class); var settings = mockStatic(Tweaks.class);
                 var config = mockStatic(SkyFadeConfig.class); var packs = mockStatic(ShaderPacks.class)) {
                client.when(Minecraft::getInstance).thenReturn(mc);
                settings.when(Tweaks::skyFade).thenReturn(true);
                assertTrue(SkyFade.vanillaFog());
                assertFalse(SkyFade.cloudPicture());
                assertFalse(SkyFade.skyExtras());
                assertFalse(SkyFade.fullExtras());
                SkyFade.switched();
                verify(mc).reloadResourcePacks();
                assertTrue(SkyFade.active());
                assertFalse(SkyFade.activeWith(false));
                assertFalse(SkyFade.skyReady());
                SkyFade.skyCopied();
                assertTrue(SkyFade.skyReady());
                assertFalse(SkyFade.suppressFogOcclusion());
                config.when(SkyFadeConfig::sodiumFogOcclusionOff).thenReturn(true);
                assertTrue(SkyFade.suppressFogOcclusion());
                packs.when(ShaderPacks::inUse).thenReturn(true);
                SkyFade.invalidatePause();
                assertTrue(SkyFade.shaderPack());
                assertFalse(SkyFade.activeWith(true));
                assertFalse(SkyFade.active());
                assertFalse(SkyFade.suppressFogOcclusion());
                assertFalse(SkyFade.atmospherics());
                packs.when(ShaderPacks::inUse).thenReturn(false);
                when(loader.isModLoaded("voxy")).thenReturn(true);
                when(loader.isModLoaded("atmospherics")).thenReturn(true);
                mc.level = mock(ClientLevel.class);
                SkyFade.invalidatePause();
                assertTrue(SkyFade.voxyNeedsChunks());
                assertTrue(SkyFade.atmospherics());
                assertTrue(SkyFade.suppressFogOcclusion());
                assertFalse(SkyFade.active());
                config.when(SkyFadeConfig::voxyPause).thenReturn(SkyFadeConfig.VOXY_PAUSE_ALWAYS);
                assertFalse(SkyFade.activeWith(true));
                config.when(SkyFadeConfig::voxyPause).thenReturn(SkyFadeConfig.VOXY_PAUSE_NEVER);
                SkyFade.voxyHookRan();
                SkyFade.invalidatePause();
                assertTrue(SkyFade.activeWith(true));
                assertTrue(SkyFade.active());
                settings.when(Tweaks::skyFade).thenReturn(false);
                SkyFade.invalidatePause();
                assertFalse(SkyFade.active());
            }
        }
    }
}
