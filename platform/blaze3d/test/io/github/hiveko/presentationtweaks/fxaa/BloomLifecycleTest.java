package io.github.hiveko.presentationtweaks.fxaa;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import io.github.hiveko.presentationtweaks.bloom.BloomSettings;
import io.github.hiveko.presentationtweaks.bloom.WorldFormat;
import io.github.hiveko.presentationtweaks.fire.FireCompat;
import io.github.hiveko.presentationtweaks.mixin.fxaa.PostChainAccessor;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.PostChain;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

class BloomLifecycleTest {

    @Test
    void retriesOnlyAfterReloadWhenChainsAreMissing() throws Exception {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var client = mock(Minecraft.class, RETURNS_DEEP_STUBS);
        var renderer = mock(GameRenderer.class);
        var field = Minecraft.class.getDeclaredField("gameRenderer");
        field.setAccessible(true);
        field.set(client, renderer);
        client.level = mock(ClientLevel.class);
        var main = mock(RenderTarget.class);
        var depth = RenderTarget.class.getDeclaredField("useDepth");
        depth.setAccessible(true);
        depth.setBoolean(main, true);
        main.width = 1919;
        main.height = 1079;
        when(main.getColorTexture()).thenReturn(mock(GpuTexture.class));
        var format = mock(WorldFormat.class);
        when(format.glowTarget(anyString(), anyInt(), anyInt())).thenAnswer(call -> {
            var target = mock(TextureTarget.class);
            target.width = call.getArgument(1);
            target.height = call.getArgument(2);
            return target;
        });
        var glow = mock(PostChain.class, withSettings().extraInterfaces(PostChainAccessor.class));
        when(((PostChainAccessor) glow).presentationTweaks$passes()).thenReturn(List.of());
        var fallback = mock(PostChain.class);
        var manager = client.getShaderManager();
        try (var game = mockStatic(Minecraft.class); var window = mockStatic(FxaaGame.class);
             var settings = mockStatic(BloomSettings.class); var packs = mockStatic(ShaderPacks.class);
             var formats = mockStatic(WorldFormat.class); var fire = mockStatic(FireCompat.class);
             var render = mockStatic(RenderSystem.class); var chains = mockStatic(BloomChain.class);
             var world = mockStatic(WorldDepth.class); var options = mockStatic(BloomGame.class)) {
            game.when(Minecraft::getInstance).thenReturn(client);
            window.when(() -> FxaaGame.mainTarget(renderer)).thenReturn(main);
            formats.when(() -> WorldFormat.of(main)).thenReturn(format);
            var bloom = new BloomPass();
            assertFalse(bloom.preload(client));
            render.when(RenderSystem::isOnRenderThread).thenReturn(true);
            settings.when(BloomSettings::available).thenReturn(true);
            settings.when(BloomSettings::strength).thenReturn(1f);
            when(manager.getPostChain(BloomChain.CHAIN_ID, BloomChain.TARGETS)).thenReturn(null);
            when(manager.getPostChain(BloomChain.CLEAN_UP, BloomChain.CLEAN_UP_TARGETS)).thenReturn(null);
            assertFalse(bloom.preload(client));
            bloom.beginFrame();
            assertFalse(bloom.active());
            when(manager.getPostChain(BloomChain.CHAIN_ID, BloomChain.TARGETS)).thenReturn(glow);
            when(manager.getPostChain(BloomChain.CLEAN_UP, BloomChain.CLEAN_UP_TARGETS)).thenReturn(fallback);
            bloom.retry();
            assertFalse(bloom.preload(client));
            bloom.reloaded();
            assertTrue(bloom.preload(client));

            when(manager.getPostChain(BloomChain.CLEAN_UP, BloomChain.CLEAN_UP_TARGETS)).thenReturn(null);
            bloom.beginFrame();
            assertFalse(bloom.active());
            when(manager.getPostChain(BloomChain.CLEAN_UP, BloomChain.CLEAN_UP_TARGETS)).thenReturn(fallback);
            bloom.retry();
            assertFalse(bloom.preload(client));
            bloom.reloaded();
            assertTrue(bloom.preload(client));
            bloom.beginFrame();
            assertTrue(bloom.active());
            assertSame(glow, bloom.chain());
            assertSame(fallback, bloom.cleanUpChain());
            assertTrue(BloomPass.meshTagging());
            assertSame(format, BloomPass.format());
            assertTrue(BloomPass.marking());
            bloom.finish();
            bloom.beginFrame();
            assertTrue(bloom.active());
            verify(glow).addToFrame(any(), eq(1919), eq(1079), any());
            assertThrows(IllegalStateException.class, () -> bloom.configure(renderer, 1));
            options.when(() -> BloomGame.projection(renderer)).thenReturn(new Matrix4f().zero(), new Matrix4f());
            assertThrows(IllegalStateException.class, () -> bloom.configure(renderer, 1));
            assertDoesNotThrow(() -> bloom.configure(renderer, 1));
            var failure = new IllegalStateException("depth lost");
            BloomPass.depthFailed(failure);
            assertSame(failure, assertThrows(IllegalStateException.class, () -> bloom.configure(renderer, 1)));
            BloomPass.skyFailed(failure);
            assertTrue(BloomPass.skyFailure());
            BloomPass.terrainFailed(failure);
            bloom.beginFrame();
            assertFalse(BloomPass.marking());
            bloom.retry();
            assertFalse(BloomPass.skyFailure());
            options.when(() -> BloomGame.improvedTransparency(client)).thenReturn(true);
            bloom.beginFrame();
            assertFalse(bloom.active());
            assertFalse(bloom.preload(client));
            options.when(() -> BloomGame.improvedTransparency(client)).thenReturn(false);
            settings.when(BloomSettings::strength).thenReturn(0f);
            bloom.beginFrame();
            assertFalse(BloomPass.meshTagging());
            assertFalse(bloom.active());
            bloom.release();
        }
    }
}
