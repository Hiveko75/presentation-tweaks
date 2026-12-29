package io.github.hiveko.presentationtweaks.skyfade;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.github.hiveko.presentationtweaks.Tweaks;
import io.github.hiveko.presentationtweaks.skyfade.config.SkyFadeConfig;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

class SkyExtrasTest {
    @Test
    void restoresOnlyValidBiomeRangesAndDoesNotReuseLastFramesFog() {
        var camera = mock(Camera.class);
        var level = mock(ClientLevel.class);
        var data = mock(FogData.class);
        var tint = new Vector4f(0.25f, 0.5f, 1, 0.25f);
        when(camera.getFluidInCamera()).thenReturn(FogType.WATER);
        when(camera.position()).thenReturn(new Vec3(0, 20, 0));
        try (var config = mockStatic(SkyFadeConfig.class);
             var switches = mockStatic(Tweaks.class);
             var sky = mockStatic(SkyFade.class)) {
            assertTrue(SkyExtras.plainFog());
            SkyExtras.fog(null, level, data, tint);
            assertNull(SkyExtras.dhBiomeFog());
            SkyExtras.biomeFog(4, 20);
            data.environmentalStart = 1e10f;
            SkyExtras.fog(camera, level, data, tint);
            assertEquals(1e10f, data.environmentalStart);
            assertFalse(SkyExtras.plainFog());
            assertEquals(new Vector4f(0.25f, 0.5f, 1, 1), SkyExtras.colour());
            config.when(SkyFadeConfig::dhBiomeFog).thenReturn(true);
            for (float[] pair : new float[][] {{10, 4}, {1e10f, 2e10f}, {0, 1e10f}}) {
                SkyExtras.biomeFog(pair[0], pair[1]);
                SkyExtras.fog(camera, level, data, tint);
                assertNull(SkyExtras.dhBiomeFog());
            }
            SkyExtras.biomeFog(4, 20);
            SkyExtras.fog(camera, level, data, tint);
            assertEquals(4f, data.environmentalStart);
            assertEquals(20f, data.environmentalEnd);
            assertArrayEquals(new float[] {4f, 20f}, SkyExtras.dhBiomeFog());
            SkyExtras.biomeFog(7, 11);
            SkyExtras.fog(camera, level, data, tint);
            assertNull(SkyExtras.dhBiomeFog());
            assertEquals(4f, data.environmentalStart);
            assertFalse(SkyExtras.prepare());
            switches.when(Tweaks::skyFade).thenReturn(true);
            assertFalse(SkyExtras.prepare());
            config.when(SkyFadeConfig::horizonCover).thenReturn(true);
            assertTrue(SkyExtras.prepare());
            var basis = new Matrix4f();
            assertTrue(SkyExtras.bandTransform(basis).m31() > SkyExtras.bowlTransform(basis).m31());
            assertEquals(new Matrix4f(), basis);
            when(camera.position()).thenReturn(new Vec3(0, -100, 0));
            SkyExtras.fog(camera, level, data, tint);
            assertTrue(SkyExtras.prepare());
            sky.when(SkyFade::atmospherics).thenReturn(true);
            assertFalse(SkyExtras.prepare());
            sky.when(SkyFade::active).thenReturn(true);
            assertTrue(SkyExtras.prepare());
            sky.when(SkyFade::shaderPack).thenReturn(true);
            assertFalse(SkyExtras.prepare());
        }
    }
}
