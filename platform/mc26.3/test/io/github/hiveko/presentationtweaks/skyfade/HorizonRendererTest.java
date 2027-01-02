package io.github.hiveko.presentationtweaks.skyfade;

import static org.mockito.Mockito.*;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

class HorizonRendererTest {
    @Test
    void drawsAllBandSegmentsAndOneBowlAndReusesBothBuffers() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var pass = mock(RenderPass.class);
        try (var sky = mockStatic(SkyExtras.class);
             var render = mockStatic(RenderSystem.class, RETURNS_DEEP_STUBS)) {
            HorizonRenderer.draw(pass, 0f);
            verifyNoInteractions(pass);
            sky.when(SkyExtras::prepare).thenReturn(true);
            sky.when(SkyExtras::colour).thenReturn(new Vector4f(1));
            sky.when(() -> SkyExtras.bandTransform(any())).thenAnswer(call -> call.getArgument(0));
            sky.when(() -> SkyExtras.bowlTransform(any())).thenAnswer(call -> call.getArgument(0));
            sky.when(() -> SkyExtras.failed(any())).thenAnswer(call -> {
                throw new AssertionError((Throwable) call.getArgument(0));
            });
            render.when(RenderSystem::getModelViewMatrixCopy).thenAnswer(call -> new Matrix4f());
            HorizonRenderer.draw(pass, 0f);
            HorizonRenderer.draw(pass, 0f);
            verify(pass, times(96)).draw(eq(4), eq(1), anyInt(), eq(0));
            verify(pass, times(2)).draw(18, 1, 0, 0);
            verify(RenderSystem.getDevice(), times(2)).createBuffer(any(java.util.function.Supplier.class), anyInt(), any(java.nio.ByteBuffer.class));
            verify(pass, times(2)).popDebugGroup();

            // After the sky: a pass of its own on the same picture, closed again.
            var own = mock(RenderPass.class);
            var target = mock(com.mojang.blaze3d.pipeline.RenderTarget.class);
            when(RenderSystem.getDevice().createCommandEncoder().createRenderPass(any(), any(), any(), any(), any())).thenReturn(own);
            HorizonRenderer.draw(target, 0f);
            verify(own, times(48)).draw(eq(4), eq(1), anyInt(), eq(0));
            verify(own).close();
            sky.when(SkyExtras::prepare).thenReturn(false);
            HorizonRenderer.draw(target, 0f);
            verify(own).close();
        }
    }
}
