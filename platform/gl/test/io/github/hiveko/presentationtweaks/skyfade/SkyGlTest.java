package io.github.hiveko.presentationtweaks.skyfade;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mockStatic;

class SkyGlTest {
    @Test
    void creatingTheCloudFallbackPreservesTheBoundSkyAndActiveUnit() {
        int skyUnit = GL13.GL_TEXTURE0 + SkyGl.UNIT;
        int originalUnit = GL13.GL_TEXTURE0 + 1;
        var active = new AtomicInteger(originalUnit);
        var bindings = new ArrayList<>(List.of(42));
        try (var textures = mockStatic(GL11.class); var units = mockStatic(GL13.class)) {
            textures.when(GL11::glGenTextures).thenReturn(73);
            textures.when(() -> GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE)).thenAnswer(call -> active.get());
            units.when(() -> GL13.glActiveTexture(anyInt())).thenAnswer(call -> {
                active.set(call.getArgument(0));
                return null;
            });
            textures.when(() -> GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D)).thenAnswer(call -> {
                assertEquals(skyUnit, active.get());
                return bindings.getLast();
            });
            textures.when(() -> GL11.glBindTexture(anyInt(), anyInt())).thenAnswer(call -> {
                assertEquals(skyUnit, active.get());
                bindings.add(call.getArgument(1));
                return null;
            });
            assertEquals(73, SkyGl.create(1, 1));
            assertEquals(List.of(42, 73, 42), bindings);
            assertEquals(originalUnit, active.get());
        }
    }

    @Test
    void copyRestoresFramebuffersAndUsesCloudTexturesOnlyAsAPair() {
        var active = new AtomicInteger(GL13.GL_TEXTURE0);
        var scissor = new AtomicInteger();
        var bindings = new java.util.HashMap<Integer, Integer>();
        var frames = new java.util.HashMap<Integer, Integer>();
        var ids = new AtomicInteger(100);
        try (var textures = mockStatic(GL11.class); var units = mockStatic(GL13.class);
             var shaders = mockStatic(GL20.class); var fb = mockStatic(GL30.class);
             var clouds = mockStatic(CloudTexture.class); var sky = mockStatic(SkyFade.class)) {
            textures.when(GL11::glGenTextures).thenAnswer(call -> ids.incrementAndGet());
            textures.when(() -> GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE)).thenAnswer(call -> active.get());
            units.when(() -> GL13.glActiveTexture(anyInt())).thenAnswer(call -> {
                active.set(call.getArgument(0));
                return null;
            });
            textures.when(() -> GL11.glBindTexture(anyInt(), anyInt())).thenAnswer(call -> {
                bindings.put(active.get() - GL13.GL_TEXTURE0, call.getArgument(1));
                return null;
            });
            textures.when(() -> GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING)).thenReturn(11);
            textures.when(() -> GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING)).thenReturn(13);
            textures.when(() -> GL11.glIsEnabled(GL11.GL_SCISSOR_TEST)).thenReturn(true, false);
            textures.when(() -> GL11.glDisable(GL11.GL_SCISSOR_TEST)).thenAnswer(call -> {
                scissor.incrementAndGet();
                return null;
            });
            textures.when(() -> GL11.glEnable(GL11.GL_SCISSOR_TEST)).thenAnswer(call -> {
                scissor.decrementAndGet();
                return null;
            });
            fb.when(GL30::glGenFramebuffers).thenReturn(27, 28);
            fb.when(() -> GL30.glBindFramebuffer(anyInt(), anyInt())).thenAnswer(call -> {
                frames.put(call.getArgument(0), call.getArgument(1));
                return null;
            });
            SkyGl.bind();
            SkyGl.copyFromTexture(0, 100, 100);
            SkyGl.copyFromFramebuffer(0, 100, 100);
            SkyGl.copyFromTexture(9, 0, 100);
            SkyGl.copyFromFramebuffer(9, 100, 0);
            assertEquals(100, ids.get());
            SkyGl.copyFromTexture(9, 100, 100);
            assertEquals(0, scissor.get());
            assertEquals(11, frames.get(GL30.GL_READ_FRAMEBUFFER));
            assertEquals(13, frames.get(GL30.GL_DRAW_FRAMEBUFFER));
            SkyGl.copyFromFramebuffer(8, 100, 100);
            assertEquals(101, ids.get());
            SkyGl.copyFromTexture(9, 100, 120);
            SkyGl.copyFromTexture(9, 120, 120);
            assertEquals(103, ids.get());
            textures.when(() -> GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM)).thenReturn(7);
            shaders.when(() -> GL20.glGetUniformLocation(7, ShaderPatch.SAMPLER)).thenReturn(-1, 1);
            shaders.when(() -> GL20.glGetUniformLocation(7, ShaderPatch.CLOUDS)).thenReturn(-1, 2);
            shaders.when(() -> GL20.glGetUniformLocation(7, ShaderPatch.CLOUDS_DEPTH)).thenReturn(3, -1, 3);
            SkyGl.bind();
            assertEquals(103, ids.get());
            SkyGl.bind();
            assertEquals(104, bindings.get(13));
            SkyGl.bind();
            sky.when(SkyFade::skyReady).thenReturn(true);
            SkyGl.bind();
            assertEquals(103, bindings.get(13));
            assertEquals(104, bindings.get(14));
            clouds.when(CloudTexture::colorId).thenReturn(77);
            SkyGl.bind();
            assertEquals(104, bindings.get(14));
            assertEquals(104, bindings.get(15));
            clouds.when(CloudTexture::depthId).thenReturn(79);
            SkyGl.bind();
            assertEquals(77, bindings.get(14));
            assertEquals(79, bindings.get(15));
            assertEquals(GL13.GL_TEXTURE0, active.get());
            assertEquals(104, ids.get());
        }
    }
}
