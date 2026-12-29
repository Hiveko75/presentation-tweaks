package io.github.hiveko.presentationtweaks.bloom;

import java.lang.invoke.MethodHandles;
import java.util.Map;
import java.util.Optional;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.metadata.ModMetadata;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

/** Simulate one installation per JVM. Only the loader and the on-disk fingerprint lookup are stubbed. */
class SodiumPreloadTest {
    @Test
    void selectsThePreloadRouteForTheInstalledSodiumVersion() throws ReflectiveOperationException {
        String version = System.getProperty("bloom.sodium");
        String installed = version + "+mc26.3";
        boolean modern = version.equals("0.9.3") || version.equals("0.9.4");
        boolean supported = modern || version.equals("0.9.2") || version.equals("0.9.3-beta.1");
        FabricLoader loader = mock(FabricLoader.class);
        var game = container("26.3");
        var sodium = container(installed);
        when(loader.isModLoaded("cbbg")).thenReturn(true);
        when(loader.getModContainer("minecraft")).thenReturn(game);
        when(loader.getModContainer("sodium")).thenReturn(sodium);

        try (var fabric = mockStatic(FabricLoader.class);
             var checks = mockStatic(BloomTerrainChecks.class)) {
            fabric.when(FabricLoader::getInstance).thenReturn(loader);
            checks.when(() -> BloomTerrainChecks.matches(eq("sodium"), eq(installed), anyMap()))
                    .thenAnswer(call -> {
                        Map<String, String> classes = call.getArgument(2);
                        assertEquals(7, classes.size());
                        assertTrue(classes.keySet().stream().anyMatch(path -> path.endsWith("/ShaderChunkRenderer.class")));
                        return true;
                    });
            assertEquals(supported, BloomSettings.available());
            Class<?> policy = Class.forName(BloomTerrainPreload.class.getName() + "$Supported");
            var lookup = MethodHandles.privateLookupIn(policy, MethodHandles.lookup());
            assertEquals(supported, (boolean) lookup.findStaticVarHandle(policy, "VALUE", boolean.class).get());
            assertEquals(modern, (boolean) lookup.findStaticVarHandle(policy, "NEW", boolean.class).get());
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
