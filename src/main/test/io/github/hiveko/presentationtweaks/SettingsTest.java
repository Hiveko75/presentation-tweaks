package io.github.hiveko.presentationtweaks;

import static io.github.hiveko.presentationtweaks.StaticCalls.assertCalls;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static io.github.hiveko.presentationtweaks.skyfade.config.SkyFadeConfig.*;

import io.github.hiveko.presentationtweaks.bloom.BloomSettings;
import io.github.hiveko.presentationtweaks.fire.TightFire;
import io.github.hiveko.presentationtweaks.fxaa.Fxaa;
import io.github.hiveko.presentationtweaks.fxaa.FxaaCompat;
import io.github.hiveko.presentationtweaks.fxaa.ShaderPacks;
import io.github.hiveko.presentationtweaks.light.ExplosionLightSettings;
import io.github.hiveko.presentationtweaks.skyfade.SkyFade;
import io.github.hiveko.presentationtweaks.fire.FireCompat;
import net.minecraft.client.Minecraft;
import java.io.IOException;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.Properties;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.ModMetadata;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SettingsTest {
    @Test
    void roundTripsPropertiesWithoutLosingWhitespaceOrSpecialCharacters() throws IOException {
        var properties = new Properties();
        String key = "#! \\=:\t\nø";
        String value = " leading space\\\t\n\r\f水";
        properties.load(new StringReader(TweaksSettings.line(key, value)));
        assertEquals(value, properties.getProperty(key));
    }

    @Test
    void clientSession(@TempDir Path dir) throws IOException, ReflectiveOperationException {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var loader = mock(FabricLoader.class);
        when(loader.getConfigDir()).thenReturn(dir);
        try (var fabric = mockStatic(FabricLoader.class)) {
            fabric.when(FabricLoader::getInstance).thenReturn(loader);
            migrate(dir);
            coldReads();
            switches();
            packGlow(loader);
            skyOptions();
            visualEffects(loader);
            mixinSelection(loader);
            editsSurviveReadAndWriteErrors(dir);
        }
    }

    private static void migrate(Path dir) throws IOException {
        Files.writeString(dir.resolve("convenience-tweaks.properties"), "clean_name_tags=FALSE\n");
        Files.writeString(dir.resolve("sky-fade.properties"), "fade_width=64\nvoxy_pause= \n");
        assertEquals("fallback", TweaksSettings.get("absent", "fallback"));
        assertTrue(Tweaks.glowingTrims());
        assertFalse(Tweaks.cleanNameTags());
        assertTrue(Tweaks.hideOwnEffectParticles());
        assertEquals(MAX_BLOCKS, fadeWidth());
        assertEquals(VOXY_PAUSE_AUTO, voxyPause());
        assertEquals(Fxaa.HIGH, Tweaks.fxaaLevel());
        assertFalse(ExplosionLightSettings.available());
        assertFalse(BloomSettings.available());
        var props = new Properties();
        props.load(new StringReader(Files.readString(TweaksSettings.file())));
        assertEquals(Tweaks.FILE_KEYS.size(), props.size());
        assertTrue(props.keySet().containsAll(Tweaks.FILE_KEYS));
        assertNull(TweaksSettings.fromOtherFile("absent", "unknown"));
        Files.writeString(dir.resolve("sky-fade.properties"), "fade_width=\\uXXXX");
        assertNull(TweaksSettings.fromOtherFile("sky-fade.properties", "fade_width"));
    }

    private static void coldReads() throws ReflectiveOperationException {
        var loaded = Tweaks.class.getDeclaredField("loaded");
        loaded.setAccessible(true);
        for (String method : new String[]{"cleanNameTags", "hideOwnEffectParticles", "tightFire", "skyFade", "fxaaLevel"}) {
            loaded.setBoolean(null, false);
            var getter = Tweaks.class.getDeclaredMethod(method);
            var first = getter.invoke(null);
            assertTrue(loaded.getBoolean(null));
            assertEquals(first, getter.invoke(null));
        }
    }

    private static void packGlow(FabricLoader loader) {
        assertNotNull(Tweaks.unavailable(BloomSettings.KEY));
        assertNotNull(Tweaks.unavailable(ExplosionLightSettings.KEY));
        var mc = mock(Minecraft.class);
        try (var client = mockStatic(Minecraft.class); var redraw = mockStatic(FireCompat.class);
             var settings = mockStatic(BloomSettings.class, CALLS_REAL_METHODS)) {
            client.when(Minecraft::getInstance).thenReturn(mc);
            settings.when(BloomSettings::available).thenReturn(true);
            assertNull(Tweaks.unavailable(BloomSettings.KEY));
            when(loader.isModLoaded("salts_anti_aliasing")).thenReturn(true);
            assertNotNull(Tweaks.unavailable(BloomSettings.KEY));
            when(loader.isModLoaded("salts_anti_aliasing")).thenReturn(false);
            settings.when(BloomSettings::percent).thenReturn(50);
            Tweaks.set(BloomSettings.PACK_KEY, false);
            mc.level = mock(net.minecraft.client.multiplayer.ClientLevel.class);
            settings.when(BloomSettings::percent).thenReturn(0);
            Tweaks.set(BloomSettings.PACK_KEY, true);
            redraw.verifyNoInteractions();
            settings.when(BloomSettings::percent).thenReturn(50);
            Tweaks.set(BloomSettings.PACK_KEY, false);
            assertCalls(redraw, () -> FireCompat.redrawWorld(mc));
        }
    }

    private static void switches() {
        try (var fire = mockStatic(TightFire.class); var sky = mockStatic(SkyFade.class)) {
            for (String key : Tweaks.KEYS) {
                if (key.equals(Tweaks.FXAA) || key.equals(BloomSettings.KEY)) continue;
                Tweaks.set(key, false);
                assertFalse(Tweaks.isOn(key), key);
                Tweaks.set(key, true);
                assertTrue(Tweaks.isOn(key), key);
            }
            assertCalls(fire, () -> TightFire.apply(true), times(2));
            assertCalls(sky, SkyFade::switched, times(2));
        }
        assertFalse(Tweaks.isOn("unknown"));
        assertNull(Tweaks.unavailable(Tweaks.CLEAN_NAME_TAGS));
        try (var compat = mockStatic(FxaaCompat.class)) {
            for (int level : new int[] {Fxaa.OFF, Fxaa.MEDIUM, Fxaa.HIGH}) {
                Tweaks.cycleFxaa();
                assertEquals(level, Tweaks.fxaaLevel());
                assertEquals(level != Fxaa.OFF, Tweaks.isOn(Tweaks.FXAA));
                assertEquals(level, Fxaa.levelToDraw());
            }
            assertCalls(compat, FxaaCompat::retry, times(3));
        }
        for (String old : new String[] {"bad", "low", "true"}) {
            assertTrue(TweaksSettings.set(Tweaks.FXAA, old));
            Tweaks.reload();
            assertEquals(switch (old) {
                case "low" -> Fxaa.MEDIUM;
                case "true" -> Fxaa.HIGH;
                default -> Fxaa.OFF;
            }, Tweaks.fxaaLevel());
        }
        assertTrue(Fxaa.edgeThreshold(Fxaa.HIGH) < Fxaa.edgeThreshold(Fxaa.MEDIUM));
        assertTrue(Fxaa.minContrast(Fxaa.HIGH) < Fxaa.minContrast(Fxaa.MEDIUM));
    }

    private static void skyOptions() {
        for (boolean on : new boolean[] {false, true}) {
            setHorizonCover(on);
            setThickFogBlend(on);
            setDhBiomeFog(on);
            setVoxyKeepTerrain(on);
            setSodiumFogOcclusionOff(on);
            setCloudsThroughFade(on);
            Tweaks.reload();
            assertEquals(on, horizonCover());
            assertEquals(on, thickFogBlend());
            assertEquals(on && SkyFade.fullExtras(), thickFogBlendActive());
            assertEquals(on, dhBiomeFogSet());
            assertEquals(on, voxyKeepTerrainSet());
            assertEquals(on, sodiumFogOcclusionOffSet());
            assertEquals(on, cloudsThroughFade());
            assertEquals(on && SkyFade.cloudPicture(), cloudsSmoothActive());
        }
        for (int mode : new int[] {VOXY_PAUSE_ALWAYS, VOXY_PAUSE_NEVER, 9}) {
            setVoxyPause(mode);
            Tweaks.reload();
            assertEquals(mode == 9 ? VOXY_PAUSE_AUTO : mode, voxyPause());
        }
        try (var sky = mockStatic(SkyFade.class)) {
            sky.when(SkyFade::fullExtras).thenReturn(true);
            assertTrue(thickFogBlendActive());
            setHorizonCover(false);
            assertFalse(thickFogBlendActive());
            setHorizonCover(true);
            assertFalse(cloudsThroughFadeActive());
            sky.when(SkyFade::skyExtras).thenReturn(true);
            assertTrue(cloudsThroughFadeActive());
            sky.when(SkyFade::cloudPicture).thenReturn(true);
            setCloudsMode(CLOUDS_SMOOTH);
            assertTrue(cloudsSmoothActive());
            Tweaks.setSkyFadeOnly(false);
            assertFalse(voxyKeepTerrain());
            assertFalse(sodiumFogOcclusionOff());
            assertFalse(dhBiomeFog());
            Tweaks.setSkyFadeOnly(true);
        }
        setCloudsMode(CLOUDS_PATTERN);
        setDhBiomeFogMax(3f);
        setFadeWidth(-8);
        Tweaks.reload();
        assertEquals(1f, dhBiomeFogMax());
        assertEquals(1, fadeWidth());
        assertEquals(CLOUDS_PATTERN, cloudsMode());
        assertFalse(cloudsSmoothActive());
        setDhBiomeFogMax(-1f);
        assertEquals(0f, dhBiomeFogMax());
        for (String width : new String[] {"0", "NaN", "broken"}) {
            TweaksSettings.set("sky_fade_width", width);
            Tweaks.reload();
            assertEquals(DEFAULT_BLOCKS, fadeWidth());
        }
        Tweaks.setSkyFadeOnly(false);
        assertFalse(dhBiomeFog());
        assertFalse(voxyKeepTerrain());
        assertFalse(sodiumFogOcclusionOff());
        assertFalse(SkyFade.active());
        Tweaks.setSkyFadeOnly(true);
        assertTrue(dhBiomeFog());
        assertTrue(voxyKeepTerrain());
        assertTrue(sodiumFogOcclusionOff());
    }

    private static void visualEffects(FabricLoader loader) {
        assertFalse(SkyFade.skyReady());
        assertTrue(SkyFade.active());
        assertFalse(SkyFade.activeWith(false));
        assertFalse(SkyFade.atmospherics());
        assertTrue(SkyFade.suppressFogOcclusion());
        assertFalse(SkyFade.voxyNeedsChunks());
        SkyFade.skyCopied();
        assertTrue(SkyFade.skyReady());
        try (var packs = mockStatic(ShaderPacks.class)) {
            packs.when(ShaderPacks::inUse).thenReturn(true);
            SkyFade.invalidatePause();
            assertTrue(SkyFade.shaderPack());
            assertFalse(SkyFade.activeWith(true));
            assertFalse(SkyFade.skyReady());
            assertEquals(Fxaa.OFF, Fxaa.levelToDraw());
        }
        assertEquals(Fxaa.HIGH, Fxaa.levelToDraw());
        SkyFade.voxyHookRan();
        when(loader.isModLoaded("voxy")).thenReturn(true);
        when(loader.isModLoaded("atmospherics")).thenReturn(true);
        for (int mode : new int[] {VOXY_PAUSE_AUTO, VOXY_PAUSE_ALWAYS, VOXY_PAUSE_NEVER}) {
            setVoxyPause(mode);
            SkyFade.invalidatePause();
            assertTrue(SkyFade.voxyNeedsChunks());
            assertTrue(SkyFade.atmospherics());
            assertEquals(mode == VOXY_PAUSE_NEVER, SkyFade.activeWith(true));
        }
        assertNull(Overlaps.installed(Overlaps.GLOWING_TRIMS));
        when(loader.isModLoaded("glowing_trims")).thenReturn(true);
        assertEquals("glowing_trims", Overlaps.installedName(Overlaps.GLOWING_TRIMS));
        var container = mock(ModContainer.class);
        var metadata = mock(ModMetadata.class);
        when(metadata.getName()).thenReturn("Glowing Trims");
        when(container.getMetadata()).thenReturn(metadata);
        when(loader.getModContainer("glowing_trims")).thenReturn(Optional.of(container));
        assertEquals("Glowing Trims", Overlaps.installedName(Overlaps.GLOWING_TRIMS));
        assertNotNull(Tweaks.unavailable(Overlaps.GLOWING_TRIMS));
        when(loader.isModLoaded("sky-fade")).thenReturn(true);
        SkyFade.start();
        assertEquals(SkyFade.skyExtras(), SkyFade.dhFog());
        assertNotEquals(SkyFade.skyExtras(), SkyFade.vanillaFog());
    }

    private static void mixinSelection(FabricLoader loader) {
        var plugin = new MixinPlugin();
        plugin.onLoad("presentationtweaks.mixin");
        assertNull(plugin.getRefMapperConfig());
        assertTrue(plugin.getMixins().isEmpty());
        var targets = new java.util.HashSet<>(java.util.Set.of("Renderer"));
        plugin.acceptTargets(targets, java.util.Set.of("Other"));
        assertEquals(java.util.Set.of("Renderer"), targets);
        assertTrue(plugin.shouldApplyMixin("Renderer", "pt.mixin.unrelated"));
        assertFalse(plugin.shouldApplyMixin("Renderer", "pt.mixin.light.Explosion"));
        assertFalse(plugin.shouldApplyMixin("Renderer", "pt.mixin.bloom.CelestialBodyMixin"));
        assertFalse(plugin.shouldApplyMixin("Renderer", "pt.mixin.trims.Trim"));
        for (String[] pair : new String[][] {
                {"sodium", "SodiumFireOffsetMixin"}, {"fabric-renderer-indigo", "FabricFireOffsetMixin"},
                {"cbbg", "CbbgLastStepMixin"}}) {
            String name = "pt.mixin.fire." + pair[1];
            assertFalse(plugin.shouldApplyMixin("Renderer", name));
            when(loader.isModLoaded(pair[0])).thenReturn(true);
            assertTrue(plugin.shouldApplyMixin("Renderer", name));
        }
        when(loader.isModLoaded("tightfire")).thenReturn(true);
        assertFalse(plugin.shouldApplyMixin("Renderer", "pt.mixin.fire.FireOffset"));
        assertTrue(plugin.shouldApplyMixin("Renderer", "pt.mixin.fxaa.Game"));
        when(loader.isModLoaded("salts_anti_aliasing")).thenReturn(true);
        assertFalse(plugin.shouldApplyMixin("Renderer", "pt.mixin.fxaa.Game"));
    }

    private static void editsSurviveReadAndWriteErrors(Path dir) throws IOException {
        Path file = TweaksSettings.file();
        String broken = "keep=\\uXXXX";
        Files.writeString(file, broken);
        assertFalse(TweaksSettings.set("one", "first"));
        assertEquals(broken, Files.readString(file));
        assertEquals("first", TweaksSettings.get("one", null));
        Files.delete(file);
        Files.createDirectory(file);
        Files.writeString(file.resolve("block"), "data");
        assertFalse(TweaksSettings.set("two", "second"));
        Files.delete(file.resolve("block"));
        Files.delete(file);
        Files.writeString(file, "external=preserve\n");
        assertTrue(TweaksSettings.set("three", null));
        for (var entry : new String[][] {{"one", "first"}, {"two", "second"}, {"three", ""}, {"external", "preserve"}}) {
            assertEquals(entry[1], TweaksSettings.fromOtherFile(file.getFileName().toString(), entry[0]));
        }
        try (var files = Files.list(dir)) {
            assertFalse(files.anyMatch(path -> path.toString().endsWith(".tmp")));
        }
    }
}
