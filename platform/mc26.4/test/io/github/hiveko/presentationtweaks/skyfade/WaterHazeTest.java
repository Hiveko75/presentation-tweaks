package io.github.hiveko.presentationtweaks.skyfade;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.beash.atmospherics.render.CelestialSkyLayer;
import com.mojang.renderpearl.api.commands.RenderPass;
import io.github.hiveko.presentationtweaks.Tweaks;
import io.github.hiveko.presentationtweaks.skyfade.mixin.SkyRendererMixin;
import java.lang.invoke.MethodHandles;
import java.util.Arrays;
import net.minecraft.SharedConstants;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.material.FogType;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

class WaterHazeTest {
    private final RenderPass pass = mock(RenderPass.class);
    private final SkyRenderer sky = mock(SkyRenderer.class, withSettings().extraInterfaces(CelestialSkyLayer.class));
    private final CelestialSkyLayer layer = (CelestialSkyLayer) sky;

    private void drawn(int times) {
        WaterHaze.beforeCover(sky, pass);
        verify(layer, times(times)).atmospherics$drawPendingHorizonLayer(pass);
    }

    @Test
    void drawsTheKeptBackHazeEarlyOnlyUnderWaterWithAtmospherics() throws Throwable {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var camera = mock(Camera.class);
        var mc = mock(Minecraft.class);
        var game = mock(GameRenderer.class);
        var field = Minecraft.class.getDeclaredField("gameRenderer");
        field.setAccessible(true);
        field.set(mc, game);
        when(game.mainCamera()).thenReturn(camera);
        try (var client = mockStatic(Minecraft.class); var tweaks = mockStatic(Tweaks.class);
             MockedStatic<SkyFade> fade = mockStatic(SkyFade.class)) {
            client.when(Minecraft::getInstance).thenReturn(mc);
            tweaks.when(Tweaks::skyFade).thenReturn(true);
            fade.when(SkyFade::atmospherics).thenReturn(true);
            for (FogType type : FogType.values()) {
                if (type == FogType.WATER) continue;
                when(camera.getFogType()).thenReturn(type);
                drawn(0);
            }
            when(camera.getFogType()).thenReturn(FogType.WATER);
            tweaks.when(Tweaks::skyFade).thenReturn(false);
            drawn(0);
            tweaks.when(Tweaks::skyFade).thenReturn(true);
            fade.when(SkyFade::shaderPack).thenReturn(true);
            drawn(0);
            fade.when(SkyFade::shaderPack).thenReturn(false);
            fade.when(SkyFade::atmospherics).thenReturn(false);
            drawn(0);
            fade.when(SkyFade::atmospherics).thenReturn(true);
            drawn(1);

            // A sky without Atmospherics' part is left alone.
            WaterHaze.beforeCover(mock(SkyRenderer.class), pass);

            var hook = Arrays.stream(SkyRendererMixin.class.getDeclaredMethods())
                    .filter(m -> m.getName().equals("skyFade$beforeCover")).findFirst().orElseThrow();
            assertEquals(SkyRenderer.class.getDeclaredMethod("render", Arrays.copyOf(hook.getParameterTypes(), 3))
                    .getReturnType(), void.class);
            try (var haze = mockStatic(WaterHaze.class)) {
                var owner = mock(SkyRendererMixin.class);
                // The cast to SkyRenderer only holds once the mixin is part of that class.
                assertThrows(ClassCastException.class, () -> MethodHandles.privateLookupIn(SkyRendererMixin.class,
                        MethodHandles.lookup()).unreflect(hook).invoke(owner, null, pass, null, null));
            }

            // One failure switches the step off instead of stopping the game.
            doThrow(new IllegalStateException("changed")).when(layer).atmospherics$drawPendingHorizonLayer(pass);
            drawn(2);
            drawn(2);
        }
    }
}
