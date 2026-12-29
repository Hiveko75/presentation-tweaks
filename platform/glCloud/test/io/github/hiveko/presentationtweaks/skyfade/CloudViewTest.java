package io.github.hiveko.presentationtweaks.skyfade;

import static io.github.hiveko.presentationtweaks.StaticCalls.assertCalls;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import org.junit.jupiter.api.Test;
import com.mojang.blaze3d.opengl.GlTexture;

class CloudViewTest {
    @Test
    void exposesOnlyLiveGlTexturesFromThisFrame() {
        var main = mock(RenderTarget.class, RETURNS_DEEP_STUBS);
        var color = mock(GlTexture.class);
        var depth = mock(GlTexture.class);
        when(color.glId()).thenReturn(17);
        when(depth.glId()).thenReturn(23);
        main.width = 160;
        main.height = 120;
        try (var gl = mockStatic(SkyGl.class); var pass = mockStatic(CloudPass.class);
             var render = mockStatic(RenderSystem.class, RETURNS_DEEP_STUBS);
             var targets = mockConstruction(TextureTarget.class, withSettings().defaultAnswer(RETURNS_DEEP_STUBS))) {
            CloudTexture.copySky(main);
            gl.verifyNoInteractions();
            when(main.getColorTexture()).thenReturn(color);
            CloudTexture.copySky(main);
            assertCalls(gl, () -> SkyGl.copyFromTexture(17, 160, 120));
            pass.when(CloudPass::drawn).thenReturn(true);
            assertEquals(0, CloudTexture.colorId());
            assertEquals(0, CloudTexture.depthId());
            var target = CloudTexture.prepare(main);
            assertSame(targets.constructed().getFirst(), target);
            assertEquals(0, CloudTexture.colorId());
            when(target.getColorTexture()).thenReturn(color);
            when(target.getDepthTexture()).thenReturn(depth);
            assertEquals(17, CloudTexture.colorId());
            assertEquals(23, CloudTexture.depthId());
            when(color.isClosed()).thenReturn(true);
            assertEquals(0, CloudTexture.colorId());
            pass.when(CloudPass::drawn).thenReturn(false);
            assertEquals(0, CloudTexture.depthId());
            assertEquals(0, CloudTexture.colorId());
        }
    }
}
