package io.github.hiveko.presentationtweaks.fxaa;

import static io.github.hiveko.presentationtweaks.StaticCalls.assertCalls;
import static io.github.hiveko.presentationtweaks.StaticCalls.assertInOrder;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import io.github.hiveko.presentationtweaks.bloom.BloomSettings;
import io.github.hiveko.presentationtweaks.bloom.BloomShaders;
import io.github.hiveko.presentationtweaks.fire.FireCompat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;
import org.junit.jupiter.api.BeforeAll;
import org.mockito.MockedStatic;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL33;
import org.junit.jupiter.api.Test;

class LegacyBloomTest {

    @BeforeAll
    static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static MockedStatic.Verification depthAllocation(int width, int height) {
        return () -> GlStateManager._texImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_DEPTH_COMPONENT,
                width, height, 0, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, null);
    }

    @Test
    void keepsWorldDepthUntilResolveThenRecoversFromLostProjection() throws Exception {
        var main = mock(RenderTarget.class);
        main.frameBufferId = 19;
        main.width = 101;
        main.height = 65;
        var depth = RenderTarget.class.getDeclaredField("useDepth");
        depth.setAccessible(true);
        depth.setBoolean(main, true);
        var shader = mock(ShaderInstance.class, RETURNS_DEEP_STUBS);
        var fxaa = mock(FxaaPass.class);
        var client = mock(Minecraft.class);
        client.level = mock(ClientLevel.class);
        var renderer = Minecraft.class.getDeclaredField("gameRenderer");
        renderer.setAccessible(true);
        renderer.set(client, mock(GameRenderer.class));
        when(client.getMainRenderTarget()).thenReturn(main);
        try (var game = mockStatic(Minecraft.class);
             var settings = mockStatic(BloomSettings.class);
             var packs = mockStatic(ShaderPacks.class);
             var fire = mockStatic(FireCompat.class);
             var shaders = mockStatic(BloomShaders.class);
             var screen = mockStatic(FxaaPass.class);
             var render = mockStatic(RenderSystem.class);
             var graphics = mockStatic(GlStateManager.class);
             var gl = mockStatic(GL11.class);
             var samplers = mockStatic(GL33.class);
             var targets = mockConstruction(TextureTarget.class, (target, call) -> {
                 target.width = (int) call.arguments().get(0);
                 target.height = (int) call.arguments().get(1);
             })) {
            game.when(Minecraft::getInstance).thenReturn(client);
            settings.when(BloomSettings::available).thenReturn(true);
            settings.when(BloomSettings::strength).thenReturn(0.5f);
            shaders.when(() -> BloomShaders.screen(anyString(), anyList(), anyMap())).thenReturn(shader);
            graphics.when(GlStateManager::_genTexture).thenReturn(73, 74);
            graphics.when(() -> GlStateManager._getTexLevelParameter(GL11.GL_TEXTURE_2D, 0,
                    GL11.GL_TEXTURE_INTERNAL_FORMAT)).thenReturn(GL30.GL_RGBA16F);
            when(fxaa.picture(main)).thenReturn(mock(TextureTarget.class));
            var pass = new BloomPass();
            pass.beginFrame();
            assertTrue(pass.active());
            assertTrue(BloomPass.meshTagging());
            assertEquals(5, targets.constructed().size());
            assertEquals(26, targets.constructed().getFirst().width);
            assertEquals(3, targets.constructed().getLast().height);
            BloomPass.worldProjection(new Matrix4f());
            BloomPass.keepWorldDepth();
            BloomPass.keepWorldDepth();
            assertCalls(gl, () -> GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, 101, 65), times(2));
            var order = inOrder(GlStateManager.class, GL11.class);
            assertCalls(graphics, depthAllocation(101, 65));
            for (int i = 0; i < 2; i++) {
                assertInOrder(order, graphics, () -> GlStateManager._bindTexture(73));
                if (i == 0) assertInOrder(order, graphics, depthAllocation(101, 65));
                assertInOrder(order, graphics, () -> GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, 19));
                assertInOrder(order, gl, () -> GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, 101, 65));
                assertInOrder(order, graphics, () -> GlStateManager._bindTexture(0));
            }
            main.width = 117;
            main.height = 71;
            main.frameBufferId = 23;
            BloomPass.keepWorldDepth();
            assertInOrder(order, graphics, () -> GlStateManager._deleteTexture(73));
            assertInOrder(order, graphics, () -> GlStateManager._bindTexture(74));
            assertInOrder(order, graphics, depthAllocation(117, 71));
            assertInOrder(order, graphics, () -> GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, 23));
            assertInOrder(order, gl, () -> GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, 117, 71));
            assertInOrder(order, graphics, () -> GlStateManager._bindTexture(0));
            assertCalls(graphics, depthAllocation(117, 71));
            assertCalls(graphics, GlStateManager::_genTexture, times(2));
            assertTrue(pass.draw(fxaa, 1));
            verify(shader, times(2)).setSampler("WorldDepthSampler", 74);
            assertCalls(graphics, () -> GlStateManager._deleteTexture(74), never());
            assertFalse(pass.active());
            assertFalse(BloomPass.marking());
            pass.beginFrame();
            assertFalse(pass.draw(fxaa, 1));
            verify(main).bindWrite(true);
            assertCalls(graphics, () -> GlStateManager._deleteTexture(74));
            for (var target : targets.constructed()) verify(target).destroyBuffers();
            pass.beginFrame();
            assertFalse(pass.active());
            pass.retry();
            pass.beginFrame();
            BloomPass.worldProjection(new Matrix4f().zero());
            assertFalse(pass.draw(fxaa, 1));
            pass.retry();
            pass.beginFrame();
            BloomPass.worldProjection(new Matrix4f());
            assertTrue(pass.draw(fxaa, 1));
            // A resize after the copy cannot use that old depth with the new picture.
            pass.beginFrame();
            BloomPass.worldProjection(new Matrix4f());
            BloomPass.keepWorldDepth();
            main.width++;
            assertFalse(pass.draw(fxaa, 1));
            assertFalse(pass.active());
            var error = new IllegalStateException("test");
            pass.beginFrame();
            assertTrue(pass.active());
            BloomPass.worldProjection(new Matrix4f());
            clearInvocations(main);
            BloomPass.terrainFailed(error);
            assertTrue(pass.active());
            BloomPass.keepWorldDepth();
            assertFalse(pass.draw(fxaa, 1));
            verify(main).bindWrite(true);
            BloomPass.skyFailed(error);
            assertTrue(BloomPass.skyFailure());
            pass.beginFrame();
            assertFalse(pass.active());
            pass.reloaded();
            assertFalse(BloomPass.skyFailure());
            game.when(Minecraft::useShaderTransparency).thenReturn(true);
            pass.beginFrame();
            assertFalse(pass.active());
            game.when(Minecraft::useShaderTransparency).thenReturn(false);
            pass.beforeTargetDestroyed(main);
            settings.when(BloomSettings::strength).thenReturn(0f);
            pass.beginFrame();
            assertFalse(BloomPass.meshTagging());
            assertFalse(pass.active());
            pass.close();
        }
    }
}
