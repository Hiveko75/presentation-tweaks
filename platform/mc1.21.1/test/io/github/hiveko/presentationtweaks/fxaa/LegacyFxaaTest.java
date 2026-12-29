package io.github.hiveko.presentationtweaks.fxaa;

import static io.github.hiveko.presentationtweaks.StaticCalls.assertCalls;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL33;
import org.junit.jupiter.api.Test;

class LegacyFxaaTest {
    @Test
    void releasesSamplerAfterShaderFailureAndRetriesOnRequest() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var main = mock(RenderTarget.class);
        main.width = 200;
        main.height = 100;
        try (var game = mockStatic(Minecraft.class, RETURNS_DEEP_STUBS);
             var render = mockStatic(RenderSystem.class, RETURNS_DEEP_STUBS);
             var uploader = mockStatic(BufferUploader.class);
             var graphics = mockStatic(GlStateManager.class);
             var samplers = mockStatic(GL33.class);
             var shaders = mockConstruction(ShaderInstance.class, withSettings().defaultAnswer(RETURNS_DEEP_STUBS));
             var targets = mockConstruction(TextureTarget.class, (target, call) -> {
                 target.width = (int) call.arguments().get(0);
                 target.height = (int) call.arguments().get(1);
             })) {
            when(Minecraft.getInstance().getMainRenderTarget()).thenReturn(main);
            samplers.when(GL33::glGenSamplers).thenReturn(7, 9);
            graphics.when(() -> GlStateManager._getTexLevelParameter(anyInt(), anyInt(), anyInt()))
                    .thenReturn(GL11.GL_RGBA8, GL11.GL_RGBA, GL11.GL_RGBA16);
            var pass = new FxaaPass();
            pass.draw(Fxaa.HIGH);
            pass.draw(Fxaa.HIGH);
            assertEquals(1, targets.constructed().size());
            var shader = shaders.constructed().getFirst();
            verify(shader, times(2)).clear();
            pass.beforeTargetDestroyed(targets.constructed().getFirst());
            main.height++;
            pass.draw(Fxaa.HIGH);
            verify(targets.constructed().getFirst()).destroyBuffers();
            main.width++;
            doThrow(new IllegalStateException("simulated failure")).when(shader).apply();
            pass.draw(Fxaa.HIGH);
            pass.draw(Fxaa.HIGH);
            assertEquals(3, targets.constructed().size());
            verify(shader).close();
            assertCalls(samplers, () -> GL33.glBindSampler(0, 0), times(4));
            assertCalls(samplers, () -> GL33.glDeleteSamplers(7));
            assertCalls(render, () -> RenderSystem.depthMask(true), times(4));
            pass.retry();
            pass.draw(Fxaa.HIGH);
            assertEquals(2, shaders.constructed().size());
            pass.beforeTargetDestroyed(main);
            pass.close();
            for (var target : targets.constructed()) verify(target).destroyBuffers();
            assertCalls(samplers, () -> GL33.glDeleteSamplers(9));
        }
    }

    @Test
    void drawsOnlyForWorldFramesAndReleasesDisabledOutput() {
        try (var shader = mockStatic(Fxaa.class); var created = mockConstruction(FxaaPass.class)) {
            FxaaCompat.beginFrame();
            var pass = created.constructed().getFirst();
            shader.when(Fxaa::levelToDraw).thenReturn(Fxaa.HIGH);
            FxaaCompat.afterWorld();
            verifyNoInteractions(pass);
            FxaaCompat.worldDrawn();
            FxaaCompat.afterWorld();
            verify(pass).draw(Fxaa.HIGH);
            shader.when(Fxaa::levelToDraw).thenReturn(Fxaa.OFF);
            FxaaCompat.afterWorld();
            verify(pass).releasePicture();
            var target = mock(RenderTarget.class);
            FxaaCompat.beforeDestroy(target);
            verify(pass).beforeTargetDestroyed(target);
            FxaaCompat.retry();
            verify(pass).retry();
            FxaaCompat.close();
            verify(pass).close();
            assertEquals(1, created.constructed().size());
        }
    }
}
