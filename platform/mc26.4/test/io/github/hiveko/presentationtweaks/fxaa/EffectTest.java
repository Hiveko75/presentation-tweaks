package io.github.hiveko.presentationtweaks.fxaa;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.mojang.blaze3d.framegraph.FrameGraphBuilder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import io.github.hiveko.presentationtweaks.PreloadOptions;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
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
