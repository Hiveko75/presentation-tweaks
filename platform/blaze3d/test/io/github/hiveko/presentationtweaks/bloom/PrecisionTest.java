package io.github.hiveko.presentationtweaks.bloom;

import static io.github.hiveko.presentationtweaks.StaticCalls.assertCalls;
import static io.github.hiveko.presentationtweaks.StaticCalls.assertInOrder;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.textures.GpuTexture;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import org.junit.jupiter.api.Test;

class PrecisionTest {

    @Test
    void queriesEachNewOpenTextureAndCachesBothAnswers() {
        var low = mock(GlTexture.class);
        var high = mock(GlTexture.class);
        var closed = mock(GlTexture.class);
        when(closed.isClosed()).thenReturn(true);
        try (var gl = mockStatic(GL11.class)) {
            gl.when(() -> GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_INTERNAL_FORMAT))
                    .thenReturn(GL11.GL_RGBA8, GL30.GL_RGBA32F);
            assertFalse(GlPrecision.high(low));
            assertFalse(GlPrecision.high(low));
            assertTrue(GlPrecision.high(high));
            assertTrue(GlPrecision.high(high));
            assertFalse(GlPrecision.high(closed));
            verify(closed, never()).glId();
            assertCalls(gl, () -> GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_INTERNAL_FORMAT), times(2));
        }
    }

    @Test
    void remembersTheTextureAndRestoresPrecisionAfterAnAllocationError() {
        assertNull(WorldFormat.of(null));
        var target = mock(RenderTarget.class);
        assertNull(WorldFormat.of(target));
        assertFalse(GlPrecision.high(mock(GpuTexture.class)));
        var texture = mock(GlTexture.class);
        when(texture.glId()).thenReturn(51);
        when(target.getColorTexture()).thenReturn(texture);
        try (var gl = mockStatic(GL11.class); var made = mockConstruction(TextureTarget.class)) {
            gl.when(() -> GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D)).thenReturn(8);
            gl.when(() -> GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_INTERNAL_FORMAT))
                    .thenReturn(GL30.GL_RGBA16F);
            var format = WorldFormat.of(target);
            assertNotNull(format);
            assertTrue(GlPrecision.high(texture));
            assertEquals(0, format.index());
            var bindings = inOrder(GL11.class);
            assertInOrder(bindings, gl, () -> GL11.glBindTexture(GL11.GL_TEXTURE_2D, 51));
            assertInOrder(bindings, gl, () -> GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_INTERNAL_FORMAT));
            assertInOrder(bindings, gl, () -> GL11.glBindTexture(GL11.GL_TEXTURE_2D, 8));
            assertCalls(gl, () -> GL11.glBindTexture(GL11.GL_TEXTURE_2D, 51));
            var buffer = format.glowTarget("probe", 8, 8);
            assertSame(buffer, made.constructed().getFirst());
            assertThrows(IllegalStateException.class, () -> GlPrecision.halfFloat(() -> {
                assertEquals(GL30.GL_RGBA16F, GlPrecision.internalFormat(7));
                throw new IllegalStateException("allocation failed");
            }));
            assertEquals(7, GlPrecision.internalFormat(7));
        }
    }
}
