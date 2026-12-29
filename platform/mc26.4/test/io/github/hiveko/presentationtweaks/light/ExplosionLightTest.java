package io.github.hiveko.presentationtweaks.light;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import dev.lambdaurora.lambdynlights.api.DynamicLightsContext;
import dev.lambdaurora.lambdynlights.api.behavior.DynamicLightBehaviorManager;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

class ExplosionLightTest {
    @Test
    void fadingChangesOnlyAfterTheHoldAndStopsAtZero() {
        var light = new ExplosionLight(-0.5, 0.5, 0.5);
        var origin = new BlockPos(-1, 0, 0);
        var bounds = light.getBoundingBox();
        assertNotNull(bounds);
        assertTrue(light.hasChanged());
        assertFalse(light.hasChanged());
        assertEquals(12, light.lightAtPos(BlockPos.ZERO, 3));
        assertEquals(0, light.lightAtPos(BlockPos.ZERO, 20));
        for (int tick = 1; tick <= 12; tick++) {
            assertTrue(light.tick());
            assertEquals(tick > 8, light.hasChanged());
            assertEquals(15 - 3 * Math.max(0, tick - 8), light.lightAtPos(origin, 1));
        }
        assertFalse(light.tick());
        light.rearm();
        assertSame(bounds, light.getBoundingBox());
        assertEquals(15, light.lightAtPos(origin, 1));
        assertFalse(light.isRemoved());
        light.remove();
        assertTrue(light.isRemoved());
    }

    @Test
    void coalescesWithinSixBlocksCapsAtSixteenAndDropsOldWorldLights() {
        var loader = mock(FabricLoader.class);
        var context = mock(DynamicLightsContext.class);
        var manager = mock(DynamicLightBehaviorManager.class);
        when(context.dynamicLightBehaviorManager()).thenReturn(manager);
        var service = new ExplosionLights();
        var world = new Object();
        service.explosion(world, 0, 0, 0);
        service.tick(world);
        ExplosionLightHook.tick(world);
        ExplosionLightHook.explosion(world, 0, 0, 0);
        try (var fabric = mockStatic(FabricLoader.class)) {
            fabric.when(FabricLoader::getInstance).thenReturn(loader);
            try (var settings = mockStatic(ExplosionLightSettings.class)) {
                service.onInitializeDynamicLights(context);
                ExplosionLightHook.explosion(null, 0, 0, 0);
                ExplosionLightHook.explosion(world, 0, 0, 0);
                verifyNoInteractions(manager);
                settings.when(ExplosionLightSettings::on).thenReturn(true);
                ExplosionLightHook.tick(world);
                ExplosionLightHook.explosion(world, 0, 0, 0);
                ExplosionLightHook.explosion(world, 0, 6, 0);
                verify(manager).add(any(ExplosionLight.class));
                for (int i = 1; i < 20; i++) ExplosionLightHook.explosion(world, i * 7, 0, 0);
                verify(manager, times(16)).add(any(ExplosionLight.class));
                var next = new Object();
                ExplosionLightHook.explosion(next, 0, 0, 0);
                verify(manager, times(16)).remove(any(ExplosionLight.class));
                for (int tick = 0; tick < 13; tick++) ExplosionLightHook.tick(next);
                verify(manager, times(17)).remove(any(ExplosionLight.class));
                ExplosionLightHook.explosion(next, 0, 0, 0);
                settings.when(ExplosionLightSettings::on).thenReturn(false);
                ExplosionLightHook.tick(next);
                verify(manager, times(18)).remove(any(ExplosionLight.class));
            } finally {
                ExplosionLightHook.install(null);
            }
        }
    }
}
