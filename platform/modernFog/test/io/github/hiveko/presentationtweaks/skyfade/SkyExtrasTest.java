package io.github.hiveko.presentationtweaks.skyfade;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.github.hiveko.presentationtweaks.Tweaks;
import io.github.hiveko.presentationtweaks.skyfade.config.SkyFadeConfig;
import net.minecraft.client.renderer.fog.FogData;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import net.minecraft.SharedConstants;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class SkyExtrasTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void plainFogRequiresAnUnaffectedOverworldViewerInAir() {
        var camera = mock(Camera.class);
        var level = mock(ClientLevel.class);
        var fog = mock(FogData.class);
        var viewer = mock(net.minecraft.world.entity.LivingEntity.class);
        var color = new Vector4f(0, 0, 1, 1);
        when(camera.position()).thenReturn(Vec3.ZERO);
        try (var client = mockStatic(Minecraft.class, RETURNS_DEEP_STUBS)) {
            var mc = Minecraft.getInstance();
            when(mc.getCameraEntity()).thenReturn(viewer);
            when(camera.getFluidInCamera()).thenReturn(FogType.WATER);
            SkyExtras.fog(camera, null, fog, color);
            SkyExtras.fog(camera, level, fog, color);
            assertFalse(SkyExtras.plainFog());
            when(level.getMinY()).thenReturn(1);
            SkyExtras.fog(camera, level, fog, color);
            when(camera.getFluidInCamera()).thenReturn(FogType.NONE);
            SkyExtras.fog(camera, level, fog, color);
            assertFalse(SkyExtras.plainFog());
            when(level.dimension()).thenReturn(net.minecraft.world.level.Level.OVERWORLD);
            when(viewer.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS)).thenReturn(true, false);
            when(viewer.hasEffect(net.minecraft.world.effect.MobEffects.DARKNESS)).thenReturn(true, false);
            SkyExtras.fog(camera, level, fog, color);
            assertFalse(SkyExtras.plainFog());
            SkyExtras.fog(camera, level, fog, color);
            assertFalse(SkyExtras.plainFog());
            SkyExtras.fog(camera, level, fog, color);
            assertTrue(SkyExtras.plainFog());
            when(mc.getCameraEntity()).thenReturn(null);
            SkyExtras.fog(camera, level, null, color);
            assertFalse(SkyExtras.plainFog());
            when(mc.getCameraEntity()).thenReturn(viewer);
            SkyExtras.fog(camera, level, fog, null);
            assertTrue(SkyExtras.plainFog());
        }
    }

    @Test
    void uploadsTheBandAndBowlOnceButDrawsBothEveryFrame() {
        var mesh = new HorizonMesh<String>();
        var uploads = new java.util.ArrayList<Boolean>();
        var calls = new java.util.ArrayList<String>();
        for (int i = 0; i < 2; i++) {
            mesh.prepare(band -> {
                uploads.add(band);
                return band ? "band" : "bowl";
            });
            mesh.draw(calls, new Matrix4f(), (pass, buffer, count, vertices, transform, colour) -> {
                assertEquals(50f, transform.m00());
                assertEquals(1f, colour.w());
                pass.add(buffer + " " + count + "x" + vertices);
            });
        }
        assertEquals(java.util.List.of(true, false), uploads);
        assertEquals(java.util.List.of("band 48x4", "bowl 1x18", "band 48x4", "bowl 1x18"), calls);
    }

    @Test
    void restoresOnlyValidBiomeRangesAndDoesNotReuseLastFramesFog() {
        Object level = new Object();
        var data = mock(FogData.class);
        var tint = new Vector4f(0.25f, 0.5f, 1, 0.25f);
        try (var config = mockStatic(SkyFadeConfig.class);
             var switches = mockStatic(Tweaks.class);
             var sky = mockStatic(SkyFade.class)) {
            assertTrue(SkyExtras.plainFog());
            SkyExtras.fog(null, null, data, tint);
            assertNull(SkyExtras.dhBiomeFog());
            SkyExtras.biomeFog(4, 20);
            data.environmentalStart = 1e10f;
            SkyExtras.update(level, data, tint, true, false);
            assertEquals(1e10f, data.environmentalStart);
            assertEquals(new Vector4f(0.25f, 0.5f, 1, 1), SkyExtras.colour());
            config.when(SkyFadeConfig::dhBiomeFog).thenReturn(true);
            for (float[] pair : new float[][] {{10, 4}, {1e10f, 2e10f}, {0, 1e10f}}) {
                SkyExtras.biomeFog(pair[0], pair[1]);
                SkyExtras.update(level, data, tint, true, false);
                assertNull(SkyExtras.dhBiomeFog());
            }
            SkyExtras.biomeFog(4, 20);
            SkyExtras.update(level, data, tint, true, false);
            assertEquals(4f, data.environmentalStart);
            assertEquals(20f, data.environmentalEnd);
            assertArrayEquals(new float[] {4f, 20f}, SkyExtras.dhBiomeFog());
            SkyExtras.biomeFog(7, 11);
            SkyExtras.update(level, data, tint, true, false);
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
            SkyExtras.update(level, data, tint, false, false);
            assertTrue(SkyExtras.prepare());
            SkyExtras.update(level, data, tint, false, true);
            assertTrue(SkyExtras.prepare());
            sky.when(SkyFade::atmospherics).thenReturn(true);
            assertFalse(SkyExtras.prepare());
            sky.when(SkyFade::active).thenReturn(true);
            assertTrue(SkyExtras.prepare());
            sky.when(SkyFade::shaderPack).thenReturn(true, false);
            assertFalse(SkyExtras.prepare());
            SkyExtras.failed(new IllegalStateException("missing horizon pipeline"));
            assertFalse(SkyExtras.prepare());
        }
    }
}
