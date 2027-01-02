package io.github.hiveko.presentationtweaks.bloom;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.github.hiveko.presentationtweaks.TweaksSettings;
import io.github.hiveko.presentationtweaks.halo.SkyHalo;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.Optional;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.metadata.ModMetadata;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BloomSettingsTest {
    @Test
    void settingsAndPrepareCallbacks(@TempDir Path dir) {
        var loader = mock(FabricLoader.class);
        var game = container("26.4.1");
        var sodium = container("0.9.4+mc26.4");
        when(loader.getConfigDir()).thenReturn(dir);
        when(loader.getModContainer("minecraft")).thenReturn(game);
        when(loader.getModContainer("sodium")).thenReturn(sodium);
        when(loader.isModLoaded("cbbg")).thenReturn(true);
        try (var fabric = mockStatic(FabricLoader.class)) {
            fabric.when(FabricLoader::getInstance).thenReturn(loader);
            assertTrue(BloomSettings.available());
            percentAndFilters();
            assertTrue(BloomSettings.sunAndMoon());
            assertFalse(BloomSettings.marksSky());
            assertTrue(TweaksSettings.set(SkyHalo.KEY, "false"));
            SkyHalo.reload();
            assertTrue(BloomSettings.marksSky());
            var all = new AtomicInteger();
            var sky = new AtomicInteger();
            BloomSettings.whenEnabled(all::incrementAndGet, sky::incrementAndGet);
            BloomSettings.set(-1);
            BloomSettings.skyEnabled();
            assertEquals(0, sky.get());
            assertEquals(0f, BloomSettings.strength());
            BloomSettings.set(10);
            assertEquals(0.4f, BloomSettings.strength());
            assertEquals(0f, BloomSettings.size());
            BloomSettings.set(140);
            assertEquals(1f, BloomSettings.size());
            assertEquals(1f, BloomSettings.strength());
            assertEquals(1, all.get());
            BloomSettings.skyEnabled();
            assertEquals(1, sky.get());
            assertTrue(TweaksSettings.set(BloomSettings.SKY_KEY, "false"));
            assertTrue(TweaksSettings.set(BloomSettings.FILTER_KEY, "2,5"));
            BloomSettings.reload();
            assertEquals("100", TweaksSettings.get(BloomSettings.KEY, null));
            assertTrue(BloomSettings.filterSplit());
            assertEquals(2f, BloomSettings.filterLeft());
            assertEquals(5f, BloomSettings.filterRight());
            BloomSettings.skyEnabled();
            assertEquals(1, sky.get());
            BloomSettings.set(100);
            BloomSettings.save();
            BloomSettings.save();
            BloomSettings.reload();
            assertEquals(100, BloomSettings.percent());
        }
    }

    @Test
    void worksOnlyWithTheSodiumBuildsCheckedForEachVersion() throws Throwable {
        var loader = mock(FabricLoader.class);
        when(loader.isModLoaded("cbbg")).thenReturn(true);
        var game = container("26.4.1");
        var renderer = container("0.9.4+mc26.4");
        when(loader.getModContainer("minecraft")).thenReturn(game);
        when(loader.getModContainer("sodium")).thenReturn(renderer);
        try (var fabric = mockStatic(FabricLoader.class)) {
            fabric.when(FabricLoader::getInstance).thenReturn(loader);
            var supported = MethodHandles.privateLookupIn(BloomSettings.class, MethodHandles.lookup())
                    .findStatic(BloomSettings.class, "supported", MethodType.methodType(boolean.class));
            assertTrue((boolean) supported.invokeExact());
            String[] versions = {"1.21.1", "1.21.11", "26.1.2", "26.2", "26.3"};
            String[][] builds = {{"0.8.13+mc1.21.1", "0.8.14+mc1.21.1", "0.8.15+mc1.21.1"},
                    {"0.8.12+mc1.21.11", "0.8.14+mc1.21.11", "0.8.15+mc1.21.11"},
                    {"0.9.1+mc26.1.2", "0.9.2+mc26.1.2", "0.9.4+mc26.1.2"}, {"0.9.1+mc26.2", "0.9.2+mc26.2", "0.9.4+mc26.2"},
                    {"0.9.2+mc26.3", "0.9.3-beta.1+mc26.3", "0.9.3+mc26.3", "0.9.4+mc26.3"}};
            for (int mc = 0; mc < versions.length; mc++) {
                game = container(versions[mc]);
                when(loader.getModContainer("minecraft")).thenReturn(game);
                for (int of = 0; of < builds.length; of++) {
                    for (String build : builds[of]) {
                        renderer = container(build);
                        when(loader.getModContainer("sodium")).thenReturn(renderer);
                        assertEquals(mc == of, (boolean) supported.invokeExact(), versions[mc] + " with " + build);
                    }
                }
            }
            when(loader.isModLoaded("cbbg")).thenReturn(false);
            assertFalse((boolean) supported.invokeExact());
        }
    }

    private static void percentAndFilters() {
        assertEquals(25, BloomSettings.parse("1.0"));
        assertEquals(1, BloomSettings.parse("1"));
        assertEquals(38, BloomSettings.parse("1.5"));
        assertEquals(100, BloomSettings.parse("200.0"));
        for (String invalid : new String[] {null, "NaN", "Infinity", "-10", "bad"}) {
            assertEquals(0, BloomSettings.parse(invalid));
        }
        assertArrayEquals(new int[] {0, 6}, BloomSettings.parseFilter("9"));
        assertArrayEquals(new int[] {2, 2}, BloomSettings.parseFilter(" 2 "));
        for (String invalid : new String[] {null, "2,3,4", "-1,7", "bad"}) {
            assertArrayEquals(new int[] {6, 6}, BloomSettings.parseFilter(invalid));
        }
    }

    private static Optional<ModContainer> container(String version) {
        var mod = mock(ModContainer.class);
        var metadata = mock(ModMetadata.class);
        var number = mock(Version.class);
        when(number.getFriendlyString()).thenReturn(version);
        when(metadata.getVersion()).thenReturn(number);
        when(mod.getMetadata()).thenReturn(metadata);
        return Optional.of(mod);
    }
}
