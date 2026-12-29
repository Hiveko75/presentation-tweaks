package io.github.hiveko.presentationtweaks.bloom;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.mojang.blaze3d.systems.RenderSystem;
import com.qb20nh.cbbg.CbbgClient;
import io.github.hiveko.presentationtweaks.PreloadOptions;
import io.github.hiveko.presentationtweaks.fxaa.ShaderPacks;
import io.github.hiveko.presentationtweaks.skyfade.SodiumCheck;
import io.github.hiveko.presentationtweaks.skyfade.TerrainFadePreload;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;
import net.fabricmc.loader.api.entrypoint.EntrypointContainer;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.io.TempDir;
import java.util.Optional;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.metadata.ModMetadata;
import org.junit.jupiter.api.Test;

class PreloadTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void unknownBinariesAndMissingClassesAreRejected(@TempDir Path temp) throws Exception {
        var loader = mock(FabricLoader.class);
        try (var fabric = mockStatic(FabricLoader.class)) {
            fabric.when(FabricLoader::getInstance).thenReturn(loader);
            var expected = "0.9.4+mc26.4";
            var file = Files.writeString(temp.resolve("example"), "sample");
            var checksum = java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file));
            var classes = Map.of("example", HexFormat.of().formatHex(checksum));
            assertFalse(BloomTerrainChecks.matches("sodium", expected, classes));
            assertEquals("not installed", SodiumCheck.installed());
            var sodium = container(expected);
            when(loader.getModContainer("sodium")).thenReturn(sodium);
            assertEquals(expected, SodiumCheck.installed());
            assertFalse(BloomTerrainChecks.matches("sodium", "other", classes));
            assertFalse(BloomTerrainChecks.matches("sodium", expected, classes));
            when(sodium.orElseThrow().findPath("example")).thenReturn(Optional.of(file));
            assertTrue(BloomTerrainChecks.matches("sodium", expected, classes));
            Files.writeString(file, "modified");
            assertFalse(BloomTerrainChecks.matches("sodium", expected, classes));
            Files.delete(file);
            assertFalse(BloomTerrainChecks.matches("sodium", expected, classes));
        }
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void respectsTheProviderAndRejectsMissingPolicies() {
        var loader = mock(FabricLoader.class);
        try (var fabric = mockStatic(FabricLoader.class)) {
            fabric.when(FabricLoader::getInstance).thenReturn(loader);
            assertTrue(PreloadOptions.allowed("fxaaPreload"));
            when(loader.isModLoaded("vf_frame_trials")).thenReturn(true, false);
            assertFalse(PreloadOptions.allowed("fxaaPreload"));
            when(loader.isModLoaded("modpack-patches")).thenReturn(true);
            assertFalse(PreloadOptions.allowed("terrainPipelines"));
            assertFalse(PreloadOptions.allowed("fxaaPreload"));
            var patches = container("unknown");
            var game = container("26.4.1");
            when(loader.getModContainer("modpack-patches")).thenReturn(patches);
            when(loader.getModContainer("minecraft")).thenReturn(game);
            assertFalse(PreloadOptions.allowed("fxaaPreload"));
            EntrypointContainer<Predicate> policy = mock(EntrypointContainer.class);
            when(loader.getEntrypointContainers("hiveko:preload_policy_v1", Predicate.class)).thenReturn(List.of(policy));
            when(policy.getEntrypoint()).thenReturn(key -> key.equals("terrainPipelines"));
            when(policy.getProvider()).thenReturn(patches.orElseThrow());
            when(patches.orElseThrow().getMetadata().getId()).thenReturn("modpack-patches");
            assertFalse(PreloadOptions.allowed("fxaaPreload"));
            assertTrue(PreloadOptions.allowed("terrainPipelines"));
            when(policy.getEntrypoint()).thenThrow(new IllegalStateException());
            assertFalse(PreloadOptions.allowed("terrainPipelines"));
        }
    }

    @Test
    void gatesPreparationOnBackendAndTransparency() throws Exception {
        var loader = mock(FabricLoader.class);
        var mc = mock(Minecraft.class);
        var game = container("26.4.1");
        when(loader.getModContainer("minecraft")).thenReturn(game);
        try (var fabric = mockStatic(FabricLoader.class)) {
            fabric.when(FabricLoader::getInstance).thenReturn(loader);
            try (var client = mockStatic(Minecraft.class);
                 var render = mockStatic(RenderSystem.class, RETURNS_DEEP_STUBS);
                 var settings = mockStatic(BloomSettings.class, CALLS_REAL_METHODS);
                 var packs = mockStatic(ShaderPacks.class);
                 var warm = mockStatic(BloomPreload.class)) {
                client.when(Minecraft::getInstance).thenReturn(mc);
                assertFalse(BloomTerrainChecks.allowed(mc));
                TerrainFadePreload.run(mc);
                render.when(RenderSystem::isOnRenderThread).thenReturn(true);
                settings.when(BloomSettings::available).thenReturn(true);
                settings.when(BloomSettings::strength).thenReturn(1f);
                assertFalse(BloomTerrainChecks.allowed(mc));
                TerrainFadePreload.bloom(mc);
                var options = mock(Options.class, RETURNS_DEEP_STUBS);
                install(mc, "options", options);
                assertFalse(BloomTerrainChecks.allowed(mc));
                var renderer = mock(GameRenderer.class);
                install(mc, "gameRenderer", renderer);
                when(options.improvedTransparency().get()).thenReturn(true);
                assertFalse(BloomTerrainChecks.allowed(mc));
                TerrainFadePreload.run(mc);
                when(options.improvedTransparency().get()).thenReturn(false);
                when(renderer.useImprovedTransparency()).thenReturn(true);
                assertFalse(BloomTerrainChecks.allowed(mc));
                when(renderer.useImprovedTransparency()).thenReturn(false);
                packs.when(ShaderPacks::inUse).thenReturn(true);
                assertFalse(BloomTerrainChecks.allowed(mc));
                packs.when(ShaderPacks::inUse).thenReturn(false);
                CbbgClient.mode = CbbgClient.Mode.ENABLED;
                var info = RenderSystem.getDevice().getDeviceInfo();
                when(info.backendName()).thenReturn("other", "OpenGL", "Vulkan");
                assertFalse(BloomTerrainChecks.allowed(mc));
                assertTrue(BloomTerrainChecks.allowed(mc));
                assertTrue(BloomTerrainChecks.allowed(mc));
                var prepared = new AtomicInteger();
                BloomTerrainChecks.afterLoad(prepared::incrementAndGet);
                assertEquals(1, prepared.get());
                TerrainFadePreload.run(mc);
                assertFalse(TerrainFadePreload.warmFloat(null, null));
                CbbgClient.mode = CbbgClient.Mode.DISABLED;
                assertFalse(BloomTerrainChecks.allowed(mc));
                BloomTerrainChecks.afterLoad(prepared::incrementAndGet);
                assertEquals(1, prepared.get());
            }
        }
    }

    private static void install(Minecraft client, String name, Object value) throws Exception {
        var field = Minecraft.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(client, value);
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
