package io.github.hiveko.presentationtweaks.skyfade;

import static org.mockito.Mockito.*;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.Minecraft;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

class HorizonRendererTest {
    @Test
    void drawsAllBandSegmentsAndOneBowlAndReusesBothBuffers() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var pass = mock(RenderPass.class);
        var target = mock(RenderTarget.class);
        try (var sky = mockStatic(SkyExtras.class);
             var client = mockStatic(Minecraft.class, RETURNS_DEEP_STUBS);
             var render = mockStatic(RenderSystem.class, RETURNS_DEEP_STUBS)) {
            HorizonRenderer.draw(0f);
            verifyNoInteractions(pass);
            sky.when(SkyExtras::prepare).thenReturn(true);
            sky.when(SkyExtras::colour).thenReturn(new Vector4f(1));
            sky.when(() -> SkyExtras.bandTransform(any())).thenAnswer(call -> call.getArgument(0));
            sky.when(() -> SkyExtras.bowlTransform(any())).thenAnswer(call -> call.getArgument(0));
            sky.when(() -> SkyExtras.failed(any())).thenAnswer(call -> {
                throw new AssertionError((Throwable) call.getArgument(0));
            });
            when(Minecraft.getInstance().getMainRenderTarget()).thenReturn(target);
            when(RenderSystem.getDevice().createCommandEncoder().createRenderPass(any(), any(), any(), any(), any()))
                    .thenReturn(pass);
            HorizonRenderer.draw(0f);
            HorizonRenderer.draw(0f);
            verify(pass, times(96)).draw(intThat(offset -> offset >= 0), eq(4));
            verify(pass, times(2)).draw(0, 18);
            verify(RenderSystem.getDevice(), times(2)).createBuffer(any(java.util.function.Supplier.class), anyInt(), any(java.nio.ByteBuffer.class));
            verify(pass, times(2)).close();
        }
    }
}
