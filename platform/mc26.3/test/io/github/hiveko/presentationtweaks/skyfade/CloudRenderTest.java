package io.github.hiveko.presentationtweaks.skyfade;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import io.github.hiveko.presentationtweaks.skyfade.config.SkyFadeConfig;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.renderer.CloudRenderer;
import org.junit.jupiter.api.Test;

class CloudRenderTest {
    @Test
    void ignoresMissingInputsAndExposesOnlyCompletedFrames() {
        var main = mock(RenderTarget.class, RETURNS_DEEP_STUBS);
        var renderer = mock(CloudRenderer.class);
        var status = java.util.Arrays.stream(CloudStatus.values()).filter(mode -> mode != CloudStatus.OFF).findFirst().orElseThrow();
        var source = main.getColorTexture();
        var depth = main.getDepthTexture();
        try (var system = mockStatic(RenderSystem.class, RETURNS_DEEP_STUBS);
             var sky = mockStatic(SkyFade.class);
             var config = mockStatic(SkyFadeConfig.class);
             var targets = mockConstruction(TextureTarget.class, withSettings().defaultAnswer(RETURNS_DEEP_STUBS),
                     (picture, call) -> {
                         picture.width = (int) call.arguments().get(1);
                         picture.height = (int) call.arguments().get(2);
                     })) {
            assertFalse(CloudTexture.wanted());
            config.when(SkyFadeConfig::cloudsSmoothActive).thenReturn(true);
            assertFalse(CloudTexture.wanted());
            sky.when(SkyFade::skyReady).thenReturn(true);
            assertTrue(CloudTexture.wanted());
            CloudTexture.newFrame();
            CloudTexture.draw(renderer, status, main);
            CloudTexture.gameDrew();
            CloudTexture.draw(null, status, main);
            CloudTexture.draw(renderer, status, null);
            CloudTexture.draw(renderer, status, mock(RenderTarget.class));
            when(source.isClosed()).thenReturn(true, false);
            when(depth.isClosed()).thenReturn(true, false);
            for (int i = 0; i < 3; i++) CloudTexture.draw(renderer, status, main);
            when(source.getWidth(0)).thenReturn(800);
            CloudTexture.draw(renderer, status, main);
            assertNull(CloudTexture.color());
            assertNull(CloudTexture.depth());
            verifyNoInteractions(renderer);
            when(source.getHeight(0)).thenReturn(600);
            CloudTexture.gameDrew();
            CloudTexture.draw(renderer, status, main);
            var first = targets.constructed().getFirst();
            assertSame(first.getColorTextureView(), CloudTexture.color());
            assertSame(first.getDepthTextureView(), CloudTexture.depth());
            CloudTexture.draw(renderer, status, main);
            verify(renderer, times(2)).render(eq(status), any());
            assertEquals(1, targets.constructed().size());
            when(source.getHeight(0)).thenReturn(610);
            CloudTexture.gameDrew();
            CloudTexture.draw(renderer, status, main);
            verify(first).destroyBuffers();
            when(source.getWidth(0)).thenReturn(810);
            CloudTexture.draw(renderer, status, main);
            assertEquals(3, targets.constructed().size());
            doThrow(new IllegalStateException("simulated failure")).when(renderer).render(eq(status), any());
            CloudTexture.draw(renderer, status, main);
            assertNull(CloudTexture.color());
            assertFalse(CloudTexture.wanted());
        }
    }
}
