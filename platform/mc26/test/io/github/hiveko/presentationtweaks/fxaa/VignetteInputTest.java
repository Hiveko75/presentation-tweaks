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
