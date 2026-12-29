package io.github.hiveko.presentationtweaks.fxaa;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.mojang.blaze3d.framegraph.FramePass;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.ResourceHandle;
import java.util.Map;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

class VignetteInputTest {
    @Test
    void acceptsAnAbsentOrLinearSamplerButRejectsNearest() throws ReflectiveOperationException {
        // Both the blit class and texture API move between supported game versions.
        var predicate = java.util.Arrays.stream(FxaaGame.class.getDeclaredMethods())
                .filter(m -> m.getName().equals("linear")).findFirst().orElseThrow();
        var blitType = predicate.getParameterTypes()[0];
        var blit = mock(blitType, RETURNS_DEEP_STUBS);
        var setupMethod = blitType.getMethod("textureSetup");
        var setup = setupMethod.invoke(blit);
        var texture = setupMethod.getReturnType().getMethod("sampler0");
        var sampler = texture.invoke(setup);
        var filter = texture.getReturnType().getMethod("getMagFilter");
        var linear = filter.getReturnType().getField("LINEAR").get(null);
        var nearest = filter.getReturnType().getField("NEAREST").get(null);
        when(filter.invoke(sampler)).thenReturn(nearest, linear);
        assertEquals(false, predicate.invoke(null, blit));
        assertEquals(true, predicate.invoke(null, blit));
        when(texture.invoke(setup)).thenReturn(null);
        assertEquals(true, predicate.invoke(null, blit));
    }

    @Test
    void fileTextureIsRestoredWhenHudClosesOrTheFrameEnds() {
        var file = mock(PostPass.Input.class, RETURNS_DEEP_STUBS);
        var hud = mock(HudVignette.class, RETURNS_DEEP_STUBS);
        var pass = mock(FramePass.class);
        Map<Identifier, ResourceHandle<RenderTarget>> targets = Map.of();
        when(file.samplerName()).thenReturn("Vignette");
        when(hud.linear()).thenReturn(true);
        var source = new VignetteInput(file);
        assertEquals("Vignette", source.samplerName());
        source.addToPass(pass, targets);
        verify(file).addToPass(pass, targets);
        assertSame(file.texture(targets), source.texture(targets));
        assertFalse(source.bilinear());
        source.show(hud);
        assertSame(hud.texture(), source.texture(targets));
        assertTrue(source.bilinear());
        when(hud.texture().isClosed()).thenReturn(true);
        assertSame(file.texture(targets), source.texture(targets));
        source.clear();
        assertSame(file.texture(targets), source.texture(targets));
        assertFalse(source.bilinear());
        source.cleanup(targets);
        verify(file).cleanup(targets);
    }
}
