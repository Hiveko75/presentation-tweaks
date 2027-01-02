package io.github.hiveko.presentationtweaks.fxaa;

import static io.github.hiveko.presentationtweaks.StaticCalls.assertCalls;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.mojang.blaze3d.framegraph.FrameGraphBuilder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import io.github.hiveko.presentationtweaks.PreloadOptions;
import com.mojang.renderpearl.api.GpuFormat;
import io.github.hiveko.presentationtweaks.bloom.BloomSettings;
import io.github.hiveko.presentationtweaks.bloom.BloomTerrainChecks;
import io.github.hiveko.presentationtweaks.fire.FireCompat;
import io.github.hiveko.presentationtweaks.halo.SkyHalo;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Options;
import com.qb20nh.cbbg.CbbgClient;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import io.github.hiveko.presentationtweaks.mixin.fxaa.PostChainAccessor;
import io.github.hiveko.presentationtweaks.mixin.fxaa.PostPassAccessor;
import io.github.hiveko.presentationtweaks.mixin.fxaa.RenderTargetAccessor;
import java.nio.file.Path;
import net.minecraft.client.renderer.PostPass;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class EffectTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void replacesOnlyAnUnclippedVignetteWithLiveTextureAndIdentityPose() {
        var hud = mock(net.minecraft.client.renderer.state.gui.BlitRenderState.class, RETURNS_DEEP_STUBS);
        var renderer = mock(GameRenderer.class);
        try (var game = mockStatic(Minecraft.class, RETURNS_DEEP_STUBS); var fx = mockStatic(FxaaGame.class)) {
            assertNull(VignetteFinder.fullScreenVignette(renderer));
            fx.when(() -> FxaaGame.firstVignette(renderer)).thenReturn(hud);
            var view = hud.textureSetup().texure0();
            when(view.isClosed()).thenReturn(true, false);
            assertNull(VignetteFinder.fullScreenVignette(renderer));
            assertNotNull(hud.scissorArea());
            assertNull(VignetteFinder.fullScreenVignette(renderer));
            when(hud.scissorArea()).thenReturn(null);
            var window = Minecraft.getInstance().getWindow();
            when(hud.x1()).thenReturn(640);
            when(hud.y1()).thenReturn(480);
            when(window.getGuiScaledHeight()).thenReturn(480);
            when(window.getGuiScaledWidth()).thenReturn(800, 640);
            assertNull(VignetteFinder.fullScreenVignette(renderer));
            assertNull(VignetteFinder.fullScreenVignette(renderer));
            when(hud.u1()).thenReturn(1f);
            when(hud.v1()).thenReturn(1f);
            assertNull(VignetteFinder.fullScreenVignette(renderer));
            when(hud.pose().m00()).thenReturn(1f);
            when(hud.pose().m11()).thenReturn(1f);
            var chosen = VignetteFinder.fullScreenVignette(renderer);
            assertSame(hud, chosen.element());
            assertSame(view, chosen.texture());
            when(hud.textureSetup().texure0()).thenReturn(null);
            assertNull(VignetteFinder.fullScreenVignette(renderer));
        }
    }

    @Test
    void resourcesFollowTheirOwnerAndResizeEvenIfOnlyHeightChanges() {
        var scene = new ResolvedScene();
        var main = mock(RenderTarget.class);
        var target = mock(TextureTarget.class);
        try (var game = mockStatic(FxaaGame.class)) {
            game.when(() -> FxaaGame.newResultTarget(anyString(), anyInt(), anyInt())).thenReturn(target);
            main.width = 800;
            main.height = 600;
            assertSame(target, scene.prepare(main));
            main.height = 610;
            assertSame(target, scene.prepare(main));
            verify(target).resize(800, 610);
            scene.showOn(main);
            assertFalse(scene.shown());
            assertSame(main, scene.colorOwner(main));
            assertNull(scene.colorOwner(null));
            scene.beforeDestroy(target);
            verify(target, never()).destroyBuffers();
            scene.beforeDestroy(main);
            scene.close();
            verify(target).destroyBuffers();
        }
    }

    @Test
    void postChainWritesFallbacksAndRetryAfterResourceReload() {
        var mc = mock(Minecraft.class, RETURNS_DEEP_STUBS);
        var main = mock(RenderTarget.class);
        var result = mock(RenderTarget.class);
        var renderer = mock(GameRenderer.class);
        var ordinary = mock(PostChain.class);
        var glow = mock(PostChain.class);
        var clean = mock(PostChain.class);
        var shader = mc.getShaderManager();
        var id = Identifier.parse("presentation-tweaks:fxaa");
        when(shader.getPostChain(eq(id), anySet())).thenReturn(ordinary);
        try (var game = mockStatic(Minecraft.class);
             var render = mockStatic(RenderSystem.class);
             var policy = mockStatic(PreloadOptions.class);
             var fx = mockStatic(FxaaGame.class);
             var uniforms = mockStatic(FxaaUniforms.class);
             var created = mockConstruction(BloomPass.class);
             var scenes = mockConstruction(ResolvedScene.class);
             var vignettes = mockConstruction(FxaaVignette.class)) {
            game.when(Minecraft::getInstance).thenReturn(mc);
            fx.when(() -> FxaaGame.mainTarget(renderer)).thenReturn(main);
            var effect = new FxaaPostEffect();
            var scene = scenes.constructed().getFirst();
            var bloom = created.constructed().getFirst();
            var vignette = vignettes.constructed().getFirst();
            when(scene.prepare(main)).thenReturn(result);
            effect.beginFrame();
            verify(scene).restore();
            verify(bloom).beginFrame();
            assertFalse(effect.tookVignette(null));
            assertFalse(effect.resultShown());
            assertFalse(effect.bloomActive());
            effect.apply(renderer, Fxaa.HIGH);
            verify(bloom).release();
            mc.level = mock(ClientLevel.class);
            effect.apply(renderer, Fxaa.HIGH);
            verify(bloom).finish();
            fx.when(() -> FxaaGame.worldDrawn(renderer)).thenReturn(true);
            effect.apply(renderer, Fxaa.OFF);
            effect.apply(renderer, Fxaa.HIGH);
            verify(vignette).giveBack(ordinary);
            verify(scene, never()).showOn(main);
            when(scene.shown()).thenReturn(true);
            writeOutput(ordinary, result);
            effect.apply(renderer, Fxaa.MEDIUM);
            verify(scene).showOn(main);
            verify(vignette).finish(true);

            when(bloom.active()).thenReturn(true);
            when(bloom.chain()).thenReturn(glow);
            when(bloom.cleanUpChain()).thenReturn(clean);
            writeOutput(clean, result);
            effect.apply(renderer, Fxaa.OFF);
            verify(bloom).fail(any());
            verify(scene, times(2)).showOn(main);
            writeOutput(glow, result);
            effect.apply(renderer, Fxaa.HIGH);
            verify(scene, times(3)).showOn(main);
            when(bloom.chain()).thenReturn(null);
            when(bloom.cleanUpChain()).thenReturn(null);
            effect.apply(renderer, Fxaa.HIGH);
            verify(bloom, times(2)).fail(any());

            when(bloom.active()).thenReturn(false);
            when(shader.getPostChain(eq(id), anySet())).thenReturn(null);
            effect.apply(renderer, Fxaa.HIGH);
            when(shader.getPostChain(eq(id), anySet())).thenReturn(ordinary);
            effect.retry();
            effect.apply(renderer, Fxaa.HIGH);
            verify(scene, times(3)).showOn(main);
            effect.reloaded();
            effect.apply(renderer, Fxaa.HIGH);
            verify(scene, times(4)).showOn(main);
            effect.beforeTargetDestroyed(main);
            verify(scene).beforeDestroy(main);
            effect.preload(mc);
            verify(bloom, never()).preload(mc);
            render.when(RenderSystem::isOnRenderThread).thenReturn(true);
            policy.when(() -> PreloadOptions.allowed("fxaaPreload")).thenReturn(true);
            when(bloom.preload(mc)).thenReturn(true).thenThrow(new IllegalStateException());
            try (var levels = mockStatic(Fxaa.class)) {
                levels.when(Fxaa::levelToDraw).thenReturn(Fxaa.HIGH);
                effect.preload(mc);
                effect.preloadBloom(mc);
            }
            verify(bloom, times(2)).preload(mc);
            effect.releaseResources();
        }
    }

    @Test
    void theHaloAloneRunsThePassAndEveryPassGetsIt() {
        var mc = mock(Minecraft.class, RETURNS_DEEP_STUBS);
        mc.level = mock(ClientLevel.class);
        var main = mock(RenderTarget.class);
        var result = mock(RenderTarget.class);
        var renderer = mock(GameRenderer.class);
        var ordinary = mock(PostChain.class);
        var glow = mock(PostChain.class);
        when(mc.getShaderManager().getPostChain(eq(Identifier.parse("presentation-tweaks:fxaa")), anySet())).thenReturn(ordinary);
        float[] values = new float[SkyHalo.FLOATS];
        try (var game = mockStatic(Minecraft.class); var halo = mockStatic(SkyHalo.class);
             var fx = mockStatic(FxaaGame.class); var uniforms = mockStatic(FxaaUniforms.class);
             var created = mockConstruction(BloomPass.class); var scenes = mockConstruction(ResolvedScene.class);
             var vignettes = mockConstruction(FxaaVignette.class)) {
            game.when(Minecraft::getInstance).thenReturn(mc);
            fx.when(() -> FxaaGame.mainTarget(renderer)).thenReturn(main);
            fx.when(() -> FxaaGame.worldDrawn(renderer)).thenReturn(true);
            var effect = new FxaaPostEffect();
            var scene = scenes.constructed().getFirst();
            var bloom = created.constructed().getFirst();
            when(scene.prepare(main)).thenReturn(result);
            when(scene.shown()).thenReturn(true);
            writeOutput(ordinary, result);
            writeOutput(glow, result);
            float[] none = {};
            halo.when(() -> SkyHalo.frame(any(), any())).thenReturn(none);
            effect.apply(renderer, Fxaa.OFF);
            verify(scene, never()).showOn(main);
            halo.when(() -> SkyHalo.frame(any(), any())).thenReturn(values);
            effect.apply(renderer, Fxaa.OFF);
            verify(scene).showOn(main);
            assertCalls(uniforms, () -> FxaaUniforms.halo(ordinary, values));
            when(bloom.active()).thenReturn(true);
            when(bloom.chain()).thenReturn(glow);
            effect.apply(renderer, Fxaa.OFF);
            assertCalls(uniforms, () -> FxaaUniforms.halo(glow, values));
            when(bloom.active()).thenReturn(false);
            // the next frame without one tells the shader so
            halo.when(() -> SkyHalo.frame(any(), any())).thenReturn(none);
            effect.apply(renderer, Fxaa.MEDIUM);
            assertCalls(uniforms, () -> FxaaUniforms.halo(ordinary, none));
        }
        assertTrue(Fxaa.edgeThreshold(Fxaa.OFF) > 100f);
        assertTrue(Fxaa.minContrast(Fxaa.OFF) > 100f);
    }

    @Test
    void bloomRequiresDepthFloatColorAndBothChainsBeforeMarking() throws Exception {
        var mc = mock(Minecraft.class, RETURNS_DEEP_STUBS);
        var renderer = mock(GameRenderer.class, RETURNS_DEEP_STUBS);
        var options = mock(Options.class, RETURNS_DEEP_STUBS);
        var main = mock(RenderTarget.class, RETURNS_DEEP_STUBS);
        var shader = mc.getShaderManager();
        var glow = mock(PostChain.class);
        var cleanup = mock(PostChain.class);
        var id = Identifier.parse("presentation-tweaks:bloom_fxaa");
        var fallback = Identifier.parse("presentation-tweaks:bloom_cleanup");
        var loader = mock(FabricLoader.class);
        try (var fabric = mockStatic(FabricLoader.class)) {
            fabric.when(FabricLoader::getInstance).thenReturn(loader);
            try (var game = mockStatic(Minecraft.class);
                 var settings = mockStatic(BloomSettings.class);
                 var packs = mockStatic(ShaderPacks.class);
                 var redraw = mockStatic(FireCompat.class);
                 var render = mockStatic(RenderSystem.class);
                 var checks = mockStatic(BloomTerrainChecks.class);
                 var fx = mockStatic(FxaaGame.class);
                 var targets = mockConstruction(TextureTarget.class)) {
                game.when(Minecraft::getInstance).thenReturn(mc);
                fx.when(() -> FxaaGame.mainTarget(renderer)).thenReturn(main);
                when(shader.getPostChain(eq(id), anySet())).thenReturn(null);
                when(shader.getPostChain(eq(fallback), anySet())).thenReturn(null);
                var pass = new BloomPass();
                pass.beginFrame();
                assertFalse(pass.preload(mc));
                render.when(RenderSystem::isOnRenderThread).thenReturn(true);
                assertFalse(pass.preload(mc));
                settings.when(BloomSettings::available).thenReturn(true);
                assertFalse(pass.preload(mc));
                settings.when(BloomSettings::strength).thenReturn(1f);
                packs.when(ShaderPacks::inUse).thenReturn(true);
                pass.beginFrame();
                assertFalse(pass.preload(mc));
                packs.when(ShaderPacks::inUse).thenReturn(false);
                pass.beginFrame();
                assertTrue(BloomPass.meshTagging());
                mc.level = mock(ClientLevel.class);
                pass.beginFrame();
                install(mc, "options", options);
                when(options.improvedTransparency().get()).thenReturn(true);
                pass.beginFrame();
                assertTrue(BloomPass.meshTagging());
                packs.when(ShaderPacks::inUse).thenReturn(true);
                pass.beginFrame();
                assertFalse(pass.preload(mc));
                assertFalse(BloomPass.meshTagging());
                packs.when(ShaderPacks::inUse).thenReturn(false);
                assertCalls(redraw, () -> FireCompat.redrawWorld(mc));
                install(mc, "gameRenderer", renderer);
                var state = GameRenderer.class.getMethod("gameRenderState").getReturnType();
                doReturn(state.getDeclaredConstructor().newInstance()).when(renderer).gameRenderState();
                when(renderer.useImprovedTransparency()).thenReturn(true);
                assertFalse(pass.preload(mc));
                when(main.getColorTexture().getFormat()).thenReturn(null);
                pass.beginFrame();
                assertFalse(BloomPass.meshTagging());
                when(main.getColorTexture().getFormat()).thenReturn(GpuFormat.RGBA16_FLOAT);
                pass.beginFrame();
                assertTrue(BloomPass.meshTagging());
                // Only the explicit preload above may have requested the chain before depth is available.
                verify(shader, times(1)).getPostChain(eq(id), anySet());
                when(main.hasDepth()).thenReturn(true);
                pass.beginFrame();
                assertFalse(pass.active());
                pass.retry();
                verify(shader, times(2)).getPostChain(eq(id), anySet());
                when(shader.getPostChain(eq(id), anySet())).thenReturn(glow);
                assertFalse(pass.preload(mc));
                pass.reloaded();
                assertFalse(pass.preload(mc));
                pass.beginFrame();
                assertFalse(BloomPass.marking());
                when(shader.getPostChain(eq(fallback), anySet())).thenReturn(cleanup);
                assertFalse(pass.preload(mc));
                pass.reloaded();
                assertTrue(pass.preload(mc));
                // No accessor mixins in a headless client. A malformed chain must fail closed.
                when(main.getColorTexture().getFormat()).thenReturn(GpuFormat.RGBA32_FLOAT);
                pass.beginFrame();
                assertEquals(GpuFormat.RGBA32_FLOAT, BloomPass.format());
                assertEquals(5, targets.constructed().size());
                for (var target : targets.constructed()) verify(target).destroyBuffers();
                assertFalse(BloomPass.marking());
                assertFalse(pass.active());
                pass.release();
            }
        }
    }

    @Test
    void swapsBothColorObjectsAndRestoresBeforeDestroyingTheOriginal() {
        var scene = new ResolvedScene();
        var main = mock(RenderTarget.class, withSettings().extraInterfaces(RenderTargetAccessor.class)
                .defaultAnswer(RETURNS_DEEP_STUBS));
        var target = mock(TextureTarget.class, withSettings().extraInterfaces(RenderTargetAccessor.class)
                .defaultAnswer(RETURNS_DEEP_STUBS));
        var picture = (RenderTargetAccessor) main;
        var output = (RenderTargetAccessor) target;
        var originalTexture = main.getColorTexture();
        var originalView = main.getColorTextureView();
        var resultTexture = target.getColorTexture();
        var resultView = target.getColorTextureView();
        try (var game = mockStatic(FxaaGame.class)) {
            game.when(() -> FxaaGame.newResultTarget(anyString(), anyInt(), anyInt())).thenReturn(target);
            scene.showOn(main);
            assertFalse(scene.shown());
            scene.prepare(main);
            scene.prepare(main);
            verify(target, never()).resize(anyInt(), anyInt());
            scene.showOn(main);
            scene.showOn(main);
            assertTrue(scene.shown());
            assertSame(target, scene.colorOwner(main));
            verify(picture).presentationTweaks$setColorTexture(resultTexture);
            verify(picture).presentationTweaks$setColorTextureView(resultView);
            verify(output).presentationTweaks$setColorTexture(originalTexture);
            verify(output).presentationTweaks$setColorTextureView(originalView);
            when(main.getColorTexture()).thenReturn(resultTexture);
            when(main.getColorTextureView()).thenReturn(resultView);
            when(target.getColorTexture()).thenReturn(originalTexture);
            when(target.getColorTextureView()).thenReturn(originalView);
            scene.beforeDestroy(main);
            assertFalse(scene.shown());
            verify(picture).presentationTweaks$setColorTexture(originalTexture);
            verify(picture).presentationTweaks$setColorTextureView(originalView);
            verify(output).presentationTweaks$setColorTexture(resultTexture);
            verify(output).presentationTweaks$setColorTextureView(resultView);
            verify(target).destroyBuffers();
        }
    }

    private static PostChain readChain(Path path) throws Exception {
        var chain = mock(PostChain.class, withSettings().extraInterfaces(PostChainAccessor.class));
        var entries = BloomPassTest.readPasses(path);
        var passes = entries.stream().map(PostPass.class::cast).toList();
        when(((PostChainAccessor) chain).presentationTweaks$passes()).thenReturn(passes);
        doAnswer(call -> {
            FrameGraphBuilder frame = call.getArgument(0);
            PostChain.TargetBundle bundle = call.getArgument(3);
            for (var entry : entries) {
                var output = entry.presentationTweaks$outputTargetId();
                assertNotNull(bundle.get(output));
                bundle.replace(output, frame.importExternal(output.toString(), mock(RenderTarget.class)));
            }
            return null;
        }).when(chain).addToFrame(any(), anyInt(), anyInt(), any());
        return chain;
    }

    @Test
    void shippedBloomChainsEnableMarkingOnlyDuringAnEligibleWorldFrame() throws Exception {
        var path = Path.of(System.getProperty("bloom.chain"));
        var glow = readChain(path);
        var clean = readChain(path.resolveSibling("bloom_cleanup.json"));
        var mc = mock(Minecraft.class, RETURNS_DEEP_STUBS);
        var renderer = mock(GameRenderer.class);
        var main = mock(RenderTarget.class, RETURNS_DEEP_STUBS);
        var state = GameRenderer.class.getMethod("gameRenderState").getReturnType();
        doReturn(state.getDeclaredConstructor().newInstance()).when(renderer).gameRenderState();
        install(mc, "gameRenderer", renderer);
        mc.level = mock(ClientLevel.class);
        main.width = 640;
        main.height = 360;
        when(main.hasDepth()).thenReturn(true);
        when(main.getColorTexture().getFormat()).thenReturn(GpuFormat.RGBA16_FLOAT);
        var shader = mc.getShaderManager();
        var chainId = Identifier.parse("presentation-tweaks:bloom_fxaa");
        var cleanId = Identifier.parse("presentation-tweaks:bloom_cleanup");
        when(shader.getPostChain(eq(chainId), anySet())).thenReturn(glow);
        var malformed = mock(PostChain.class, withSettings().extraInterfaces(PostChainAccessor.class));
        when(((PostChainAccessor) malformed).presentationTweaks$passes()).thenReturn(java.util.List.of());
        when(shader.getPostChain(eq(cleanId), anySet())).thenReturn(malformed, malformed, clean);
        var loader = mock(FabricLoader.class);
        try (var fabric = mockStatic(FabricLoader.class)) {
            fabric.when(FabricLoader::getInstance).thenReturn(loader);
            try (var client = mockStatic(Minecraft.class);
                 var settings = mockStatic(BloomSettings.class);
                 var packs = mockStatic(ShaderPacks.class);
                 var render = mockStatic(RenderSystem.class, RETURNS_DEEP_STUBS);
                 var preload = mockStatic(io.github.hiveko.presentationtweaks.bloom.BloomPreload.class);
                 var checks = mockStatic(BloomTerrainChecks.class);
                 var policy = mockStatic(PreloadOptions.class);
                 var fx = mockStatic(FxaaGame.class); var redraw = mockStatic(FireCompat.class);
                 var uniforms = mockStatic(FxaaUniforms.class);
                 var targets = mockConstruction(TextureTarget.class, (target, call) -> {
                     target.width = (int) call.arguments().get(1);
                     target.height = (int) call.arguments().get(2);
                 })) {
                client.when(Minecraft::getInstance).thenReturn(mc);
                fx.when(() -> FxaaGame.mainTarget(renderer)).thenReturn(main);
                settings.when(BloomSettings::available).thenReturn(true);
                settings.when(BloomSettings::strength).thenReturn(0.75f);
                render.when(RenderSystem::isOnRenderThread).thenReturn(true);
                checks.when(() -> BloomTerrainChecks.allowed(mc)).thenReturn(true);
                policy.when(() -> PreloadOptions.allowed("fxaaPreload")).thenReturn(true);
                var pass = new BloomPass();
                assertFalse(pass.preload(mc));
                assertFalse(pass.preload(mc));
                assertFalse(pass.active());
                assertTrue(pass.preload(mc));
                pass.beginFrame();
                assertTrue(BloomPass.marking());
                assertSame(glow, pass.chain());
                assertSame(clean, pass.cleanUpChain());
                assertEquals(5, targets.constructed().size());
                var camera = renderer.gameRenderState().levelRenderState.cameraRenderState;
                var projection = camera.getClass().getField("projectionMatrix");
                var matrix = new org.joml.Matrix4f();
                projection.set(camera, matrix);
                var values = new java.util.ArrayList<float[]>();
                uniforms.when(() -> FxaaUniforms.write(any(PostPassAccessor.class), eq("BloomConfig"), any(float[].class)))
                        .thenAnswer(call -> {
                            values.add((float[]) call.getRawArguments()[2]);
                            return null;
                        });
                pass.configure(renderer, Fxaa.HIGH);
                assertEquals(7, values.size());
                for (var block : values) {
                    assertEquals(24, block.length);
                    assertEquals(0.75f, block[0]);
                    assertEquals(1f, block[1]);
                    assertEquals(1f, block[4]);
                }
                pass.finish();
                assertFalse(BloomPass.marking());
                assertFalse(pass.active());
                pass.beginFrame();
                assertEquals(5, targets.constructed().size());
                verify(glow).addToFrame(any(), eq(640), eq(360), any());
                settings.when(BloomSettings::distantLights).thenReturn(true);
                settings.when(BloomSettings::filterSplit).thenReturn(true);
                when(RenderSystem.getDevice().getDeviceInfo().isZZeroToOne()).thenReturn(true);
                values.clear();
                pass.configure(renderer, Fxaa.OFF);
                assertEquals(7, values.size());
                for (var block : values) {
                    assertEquals(0f, block[1]);
                    assertEquals(1f, block[2]);
                    assertEquals(1f, block[20]);
                    assertEquals(1f, block[23]);
                }
                matrix.zero();
                assertThrows(IllegalStateException.class, () -> pass.configure(renderer, Fxaa.OFF));
                pass.release();
                assertFalse(BloomPass.marking());
                for (var target : targets.constructed()) verify(target).destroyBuffers();
            }
        }
    }

    private static void install(Minecraft client, String name, Object value) throws Exception {
        var field = Minecraft.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(client, value);
    }

    @Test
    void skipsDoubleRoundingOnlyForFinishedFramesOutsideDemoMode() {
        var renderer = mock(GameRenderer.class);
        var target = mock(RenderTarget.class);
        var client = mock(Minecraft.class);
        try (var effects = mockConstruction(FxaaPostEffect.class);
             var level = mockStatic(Fxaa.class); var halo = mockStatic(SkyHalo.class);
             var cbbg = mockStatic(CbbgClient.class)) {
            FxaaCompat.beginFrame();
            var effect = effects.constructed().getFirst();
            verify(effect).beginFrame();
            assertFalse(CbbgLastStep.unnecessary());
            level.when(Fxaa::levelToDraw).thenReturn(Fxaa.OFF);
            FxaaCompat.afterWorld(renderer);
            verify(effect).releaseResources();
            halo.when(SkyHalo::wanted).thenReturn(true);
            FxaaCompat.afterWorld(renderer);
            verify(effect).apply(renderer, Fxaa.OFF);
            halo.when(SkyHalo::wanted).thenReturn(false);
            when(effect.bloomActive()).thenReturn(true);
            FxaaCompat.afterWorld(renderer);
            verify(effect, times(2)).apply(renderer, Fxaa.OFF);
            level.when(Fxaa::levelToDraw).thenReturn(Fxaa.HIGH);
            FxaaCompat.afterWorld(renderer);
            verify(effect).apply(renderer, Fxaa.HIGH);
            FxaaCompat.endFrame();
            assertFalse(CbbgLastStep.unnecessary());
            when(effect.resultShown()).thenReturn(true);
            cbbg.when(CbbgClient::getEffectiveMode).thenReturn(CbbgClient.Mode.DEMO);
            assertFalse(CbbgLastStep.unnecessary());
            cbbg.when(CbbgClient::getEffectiveMode).thenReturn(CbbgClient.Mode.ENABLED);
            assertTrue(CbbgLastStep.unnecessary());
            assertTrue(CbbgLastStep.unnecessary());
            when(effect.colorOwner(target)).thenReturn(target);
            assertSame(target, FxaaCompat.colorOwner(target));
            assertFalse(FxaaCompat.tookVignette(target));
            FxaaCompat.preload(client);
            FxaaCompat.preloadBloom(client);
            FxaaCompat.retry();
            FxaaCompat.reloaded();
            FxaaCompat.beforeDestroy(target);
            FxaaCompat.close();
            verify(effect).preload(client);
            verify(effect).preloadBloom(client);
            verify(effect).retry();
            verify(effect).reloaded();
            verify(effect).beforeTargetDestroyed(target);
            verify(effect, times(2)).releaseResources();
        }
    }

    private static void writeOutput(PostChain chain, RenderTarget result) {
        doAnswer(call -> {
            FrameGraphBuilder frame = call.getArgument(0);
            PostChain.TargetBundle bundle = call.getArgument(3);
            assertNotNull(bundle.get(PostChain.MAIN_TARGET_ID));
            bundle.replace(Identifier.parse("presentation-tweaks:fxaa_result"), frame.importExternal("written", result));
            return null;
        }).when(chain).addToFrame(any(), anyInt(), anyInt(), any());
    }
}
