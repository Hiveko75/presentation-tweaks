package io.github.hiveko.presentationtweaks.skyfade;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;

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
}
