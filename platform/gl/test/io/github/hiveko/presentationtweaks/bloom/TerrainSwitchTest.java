package io.github.hiveko.presentationtweaks.bloom;

import static io.github.hiveko.presentationtweaks.StaticCalls.assertCalls;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.junit.jupiter.api.Test;

class TerrainSwitchTest {

    @Test
    void clearsTheUniformForTransparentAndDisabledDraws() {
        try (var settings = mockStatic(BloomSettings.class); var pass = mockStatic(BloomPass.class);
             var dark = mockStatic(BloomDark.class); var gl = mockStatic(GL11.class); var shader = mockStatic(GL20.class)) {
            String unrelated = "not a terrain shader";
            assertSame(unrelated, BloomTerrainGl.patch(unrelated));
            BloomTerrainGl.begin(false);
            gl.verifyNoInteractions();
            settings.when(BloomSettings::available).thenReturn(true);
            assertSame(unrelated, BloomTerrainGl.patch(unrelated));
            gl.when(() -> GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM)).thenReturn(7);
            shader.when(() -> GL20.glGetUniformLocation(7, BloomTerrainSource.SWITCH)).thenReturn(3);
            BloomTerrainGl.begin(false);
            pass.when(BloomPass::marking).thenReturn(true);
            BloomTerrainGl.begin(false);
            dark.when(BloomDark::test).thenReturn(true);
            BloomTerrainGl.begin(false);
            BloomTerrainGl.begin(true);
            assertCalls(shader, () -> GL20.glUniform1i(3, 0), times(2));
            assertCalls(shader, () -> GL20.glUniform1i(3, 1));
            assertCalls(shader, () -> GL20.glUniform1i(3, 2));
            gl.when(() -> GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM)).thenReturn(0);
            BloomTerrainGl.begin(false);
            assertCalls(pass, () -> BloomPass.terrainFailed(any()));
        }
    }
}
