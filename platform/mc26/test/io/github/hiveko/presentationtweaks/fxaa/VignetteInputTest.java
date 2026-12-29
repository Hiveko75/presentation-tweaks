package io.github.hiveko.presentationtweaks.fxaa;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.mojang.blaze3d.framegraph.FramePass;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.ResourceHandle;
import com.mojang.blaze3d.pipeline.TextureTarget;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

class VignetteInputTest {
    @Test
    void theGameAdapterOnlyTakesASingleLeadingVignette() throws ReflectiveOperationException {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var blit = FxaaGame.class.getDeclaredMethod("firstVignette", GameRenderer.class).getReturnType();
        var pipeline = blit.getMethod("pipeline");
        var picture = mock(blit);
        Class<?> pipelines;
        try {
            pipelines = Class.forName("net.minecraft.client.gui.GuiPipeline");
        } catch (ClassNotFoundException earlier) {
            pipelines = Class.forName("net.minecraft.client.renderer.RenderPipelines");
        }
        when(pipeline.invoke(picture)).thenReturn(pipelines.getField("VIGNETTE").get(null));
        var elements = new java.util.ArrayList<Object>();
        var renderer = rendererWithHud(elements);
        assertNull(FxaaGame.firstVignette(renderer));
        elements.add(picture);
        assertSame(picture, FxaaGame.firstVignette(renderer));
        elements.add(mock(blit));
        assertSame(picture, FxaaGame.firstVignette(renderer));
        elements.add(0, null);
        assertNull(FxaaGame.firstVignette(renderer));
        elements.clear();
        elements.addAll(java.util.List.of(picture, picture));
        assertNull(FxaaGame.firstVignette(renderer));
        try (var client = mockStatic(Minecraft.class, RETURNS_DEEP_STUBS);
             var targets = mockConstruction(TextureTarget.class)) {
            assertNotNull(FxaaGame.mainTarget(renderer));
            var target = FxaaGame.newResultTarget("screen", 640, 360);
            assertSame(targets.constructed().getFirst(), target);
        }
    }

    private static GameRenderer rendererWithHud(java.util.List<Object> elements) throws ReflectiveOperationException {
        // The HUD moves from the access-widened renderer to the game render state in 26.1.
        var getter = Arrays.stream(GameRenderer.class.getMethods())
                .filter(m -> m.getName().equals("gameRenderState") || m.getName().equals("getGameRenderState"))
                .findFirst();
        if (getter.isEmpty()) {
            var accessor = Class.forName("io.github.hiveko.presentationtweaks.mixin.fxaa.GameRendererHudAccessor");
            var renderer = mock(GameRenderer.class, withSettings().extraInterfaces(accessor));
            var hud = accessor.getMethod("presentationTweaks$guiRenderState");
            Object state = hudState(hud.getReturnType(), elements);
            when(hud.invoke(renderer)).thenReturn(state);
            return renderer;
        }
        var renderer = mock(GameRenderer.class, RETURNS_DEEP_STUBS);
        var state = getter.get().invoke(renderer);
        var field = getter.get().getReturnType().getField("guiRenderState");
        field.setAccessible(true);
        field.set(state, hudState(field.getType(), elements));
        return renderer;
    }

    private static Object hudState(Class<?> type, java.util.List<Object> elements) {
        return mock(type, call -> {
            if (!call.getMethod().getName().equals("forEachElement")) return RETURNS_DEFAULTS.answer(call);
            var consumer = call.getMethod().getParameterTypes()[0];
            var visit = Arrays.stream(consumer.getMethods()).filter(m -> Modifier.isAbstract(m.getModifiers()))
                    .findFirst().orElseThrow();
            for (var element : elements) visit.invoke(call.getArgument(0), element);
            return null;
        });
    }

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
