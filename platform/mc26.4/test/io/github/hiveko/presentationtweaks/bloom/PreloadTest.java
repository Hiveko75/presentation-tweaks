package io.github.hiveko.presentationtweaks.bloom;

import static io.github.hiveko.presentationtweaks.StaticCalls.assertCalls;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.mojang.blaze3d.systems.RenderSystem;
import com.qb20nh.cbbg.CbbgClient;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import io.github.hiveko.presentationtweaks.Tweaks;
import io.github.hiveko.presentationtweaks.skyfade.SkyFade;
import io.github.hiveko.presentationtweaks.skyfade.TerrainFadePipeline;
import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.resources.Identifier;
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
                 var warm = mockStatic(BloomPreload.class);
                 var checks = mockStatic(BloomTerrainChecks.class, CALLS_REAL_METHODS);
                 var cbbg = mockStatic(CbbgClient.class);
                 var sky = mockStatic(SkyFade.class);
                 var tweaks = mockStatic(Tweaks.class);
                 var sodium = mockStatic(SodiumCheck.class);
                 var policy = mockStatic(PreloadOptions.class)) {
                policy.when(() -> PreloadOptions.allowed("terrainPipelines")).thenReturn(true);
                checks.when(() -> BloomTerrainChecks.matches(eq("sodium"), eq("0.9.4+mc26.4"), anyMap()))
                        .thenReturn(true);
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
                TerrainFadePreload.run(mc);
                when(options.improvedTransparency().get()).thenReturn(false);
                packs.when(ShaderPacks::inUse).thenReturn(true);
                assertFalse(BloomTerrainChecks.allowed(mc));
                packs.when(ShaderPacks::inUse).thenReturn(false);
                cbbg.when(CbbgClient::getEffectiveMode).thenReturn(CbbgClient.Mode.ENABLED);
                var info = RenderSystem.getDevice().getDeviceInfo();
                when(info.backendName()).thenReturn("other", "OpenGL", "Vulkan");
                assertFalse(BloomTerrainChecks.allowed(mc));
                assertTrue(BloomTerrainChecks.allowed(mc));
                assertTrue(BloomTerrainChecks.allowed(mc));
                // Improved Transparency holds back only the fade's own preparation on this version
                when(options.improvedTransparency().get()).thenReturn(true);
                when(renderer.useImprovedTransparency()).thenReturn(true);
                assertTrue(BloomTerrainChecks.allowed(mc));
                when(options.improvedTransparency().get()).thenReturn(false);
                when(renderer.useImprovedTransparency()).thenReturn(false);
                settings.when(BloomSettings::sunAndMoon).thenReturn(false);
                var prepared = new AtomicInteger();
                BloomTerrainChecks.afterLoad(prepared::incrementAndGet);
                assertEquals(1, prepared.get());
                try (var effects = mockStatic(io.github.hiveko.presentationtweaks.fxaa.FxaaCompat.class)) {
                    var all = new java.util.concurrent.atomic.AtomicReference<Runnable>();
                    var justSky = new java.util.concurrent.atomic.AtomicReference<Runnable>();
                    settings.when(() -> BloomSettings.whenEnabled(any(), any())).thenAnswer(call -> {
                        all.set(call.getArgument(0));
                        justSky.set(call.getArgument(1));
                        return null;
                    });
                    settings.when(BloomSettings::sunAndMoon).thenReturn(true);
                    var calls = new AtomicInteger();
                    BloomTerrainChecks.afterLoad(calls::incrementAndGet);
                    justSky.get().run();
                    assertEquals(1, calls.get());
                    render.when(RenderSystem::isOnRenderThread).thenReturn(false);
                    all.get().run();
                    assertEquals(1, calls.get());
                    render.when(RenderSystem::isOnRenderThread).thenReturn(true);
                    all.get().run();
                    assertEquals(2, calls.get());
                    assertCalls(effects, () -> io.github.hiveko.presentationtweaks.fxaa.FxaaCompat.preloadBloom(mc));
                    assertCalls(warm, () -> BloomPreload.sky(mc), times(3));
                    policy.when(() -> PreloadOptions.allowed("terrainPipelines")).thenReturn(false);
                    all.get().run();
                    assertEquals(2, calls.get());
                    policy.when(() -> PreloadOptions.allowed("terrainPipelines")).thenReturn(true);
                    BloomTerrainChecks.afterLoad(() -> { throw new LinkageError("missing optional renderer"); });
                    assertCalls(warm, () -> BloomPreload.sky(mc), times(4));
                }
                TerrainFadePreload.run(mc);
                assertFalse(TerrainFadePreload.warmFloat(null, null));
                when(options.improvedFog().get()).thenReturn(true);
                TerrainFadePreload.run(mc);
                sodium.when(SodiumCheck::matches).thenReturn(true);
                TerrainFadePreload.run(mc);
                tweaks.when(Tweaks::skyFade).thenReturn(true);
                TerrainFadePreload.run(mc);
                policy.when(() -> PreloadOptions.allowed("skyFadePipelines")).thenReturn(true);
                TerrainFadePreload.run(mc);
                assertCalls(sky, SkyFade::active);
                TerrainFadePreload.bloom(mc);
                cbbg.when(CbbgClient::getEffectiveMode).thenReturn(CbbgClient.Mode.DISABLED);
                assertFalse(BloomTerrainChecks.allowed(mc));
                BloomTerrainChecks.afterLoad(prepared::incrementAndGet);
                assertEquals(1, prepared.get());
            }
        }
    }

    @Test
    void addsFadeOnlyToTheImprovedFogSodiumOpaquePass() {
        var base = mock(RenderPipeline.class);
        try (var sky = mockStatic(SkyFade.class); var created = mockConstruction(TerrainFadePipeline.class)) {
            assertNull(TerrainFadePipeline.select(null));
            assertSame(base, TerrainFadePipeline.select(base));
            sky.when(SkyFade::active).thenReturn(true);
            when(base.getShaderDefines()).thenReturn(ShaderDefines.builder().build());
            assertSame(base, TerrainFadePipeline.select(base));
            when(base.getShaderDefines()).thenReturn(ShaderDefines.builder().define("IMPROVED_FOG").build());
            assertSame(base, TerrainFadePipeline.select(base));
            for (String id : List.of("other:blocks/block_layer_opaque", "sodium:blocks/block_layer_translucent")) {
                when(base.getShaders()).thenReturn(Map.of(com.mojang.renderpearl.api.pipeline.ShaderType.FRAGMENT,
                        Identifier.parse(id)));
                assertSame(base, TerrainFadePipeline.select(base));
            }
            when(base.getShaders()).thenReturn(Map.of(com.mojang.renderpearl.api.pipeline.ShaderType.FRAGMENT,
                    Identifier.parse("sodium:blocks/block_layer_opaque")));
            var faded = TerrainFadePipeline.select(base);
            assertNotSame(base, faded);
            assertSame(faded, TerrainFadePipeline.select(base));
            assertEquals(1, created.constructed().size());
        }
    }

    @Test
    void preloadsOnlySupportedPostPassesAndBothSkyLayouts() throws Exception {
        var loader = mock(FabricLoader.class);
        var game = container("26.4.1");
        when(loader.getModContainer("minecraft")).thenReturn(game);
        var mc = mock(Minecraft.class);
        var options = mock(Options.class, RETURNS_DEEP_STUBS);
        install(mc, "options", options);
        var invalid = mock(net.minecraft.client.renderer.PostPass.class);
        var base = mock(RenderPipeline.class);
        var moon = mock(RenderPipeline.class);
        var sun = mock(RenderPipeline.class);
        try (var fabric = mockStatic(FabricLoader.class); var render = mockStatic(RenderSystem.class);
             var sky = mockStatic(BloomSkyPipeline.class); var warm = mockStatic(TerrainFadePreload.class);
             var gamePipelines = mockStatic(net.minecraft.client.renderer.pipeline.RenderPipelines.class)) {
            fabric.when(FabricLoader::getInstance).thenReturn(loader);
            gamePipelines.when(() -> net.minecraft.client.renderer.pipeline.RenderPipelines.sky(any())).thenReturn(base);
            sky.when(() -> BloomSkyPipeline.variant(base)).thenReturn(base, moon);
            sky.when(() -> BloomSkyPipeline.variant(base, true)).thenReturn(sun);
            when(options.improvedFog().get()).thenReturn(true, false);
            BloomPreload.sky(mc);
            warm.verifyNoInteractions();
            BloomPreload.sky(mc);
            BloomPreload.sky(mc);
            assertCalls(warm, () -> TerrainFadePreload.warmFloat(eq(moon), any()), times(2));
            assertCalls(warm, () -> TerrainFadePreload.warmFloat(eq(sun), any()), times(2));
            assertEquals(0, BloomPreload.post(mc, List.of(invalid)));
        }
    }

    @Test
    void honorsBothHistoricalModIdsOnlyOnThePinnedGameAndPackVersions() {
        var loader = mock(FabricLoader.class);
        try (var fabric = mockStatic(FabricLoader.class)) {
            fabric.when(FabricLoader::getInstance).thenReturn(loader);
            when(loader.isModLoaded("vanilla-finest-fixes")).thenReturn(true);
            for (String game : List.of("26.3", "26.4.1", "26.5")) {
                var installed = container(game);
                when(loader.getModContainer("minecraft")).thenReturn(installed);
                for (String version : List.of("1.1.0+mc26.3", "1.1.0-players.2+mc26.3", "1.1.0+mc26.4")) {
                    var pack = container(version);
                    when(loader.getModContainer("vanilla-finest-fixes")).thenReturn(pack);
                    boolean compatible = game.equals("26.4.1") ? version.endsWith("mc26.4")
                            : game.equals("26.3") && version.endsWith("mc26.3");
                    assertEquals(compatible, PreloadOptions.allowed("fxaaPreload"));
                    assertFalse(PreloadOptions.allowed("terrainPipelines"));
                }
            }
            var supported = container("26.4.1");
            when(loader.getModContainer("minecraft")).thenReturn(supported);
            for (String option : List.of("performance.enabled", "performance.fxaaPreload")) {
                io.github.hiveko.vanillafinest.fixes.FixesSettings.load(Map.of(option, " false "));
                assertFalse(PreloadOptions.allowed("fxaaPreload"));
            }
            io.github.hiveko.vanillafinest.fixes.FixesSettings.load(Map.of());
            assertTrue(PreloadOptions.allowed("fxaaPreload"));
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
