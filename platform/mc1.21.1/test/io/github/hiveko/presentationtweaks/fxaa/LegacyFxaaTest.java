package io.github.hiveko.presentationtweaks.fxaa;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.mojang.blaze3d.pipeline.RenderTarget;
import org.junit.jupiter.api.Test;

class LegacyFxaaTest {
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
