package io.github.hiveko.presentationtweaks.fire;

import static io.github.hiveko.presentationtweaks.StaticCalls.assertCalls;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.github.hiveko.presentationtweaks.Tweaks;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class SodiumFireTest {
    @Test
    void appliesOnlyWhenUncontestedAndStopsTrustingChunksWithoutAWorld() throws Exception {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var loader = mock(FabricLoader.class);
        when(loader.isModLoaded("sodium")).thenReturn(true);
        var mc = mock(Minecraft.class);
        var block = Blocks.FIRE.defaultBlockState();
        var pos = BlockPos.ZERO;
        when(mc.isSameThread()).thenReturn(true);
        var states = Class.forName(TightFire.class.getName() + "$States");
        try (var fabric = mockStatic(FabricLoader.class); var game = mockStatic(Minecraft.class)) {
            fabric.when(FabricLoader::getInstance).thenReturn(loader);
            game.when(Minecraft::getInstance).thenReturn(mc);
            // Block-state accessor mixins are installed by the loader, outside this test JVM.
            try (var changes = mockStatic(states); var settings = mockStatic(Tweaks.class);
                 var render = mockStatic(FireCompat.class)) {
                TightFire.apply(true);
                settings.when(Tweaks::tightFire).thenReturn(true);
                when(loader.isModLoaded("tightfire")).thenReturn(true);
                TightFire.apply(true);
                changes.verifyNoInteractions();
                assertFalse(TightFire.installed());
                when(loader.isModLoaded("tightfire")).thenReturn(false);
                TightFire.apply(true);
                assertTrue(TightFire.shifts(block));
                assertTrue(TightFire.chunksKeepGameHeight());
                assertSame(Vec3.ZERO, TightFire.offsetWithoutWorld(block, pos));
                assertCalls(render, () -> FireCompat.redrawWorld(mc), never());
                TightFire.chunkBuilderAnswered();
                TightFire.chunkBuilderAnswered();
                assertFalse(TightFire.chunksKeepGameHeight());
                assertSame(Vec3.ZERO, TightFire.offsetWithoutWorld(block, pos));
                TightFire.chunkBuilderHasNoWorld("missing field");
                TightFire.chunkBuilderHasNoWorld("missing field");
                assertTrue(TightFire.chunksKeepGameHeight());
                mc.level = mock(ClientLevel.class);
                when(loader.isModLoaded("tightfire")).thenReturn(true);
                TightFire.apply(true);
                assertFalse(TightFire.installed());
                assertTrue(Tweaks.tightFire());
                assertCalls(render, () -> FireCompat.redrawWorld(mc));
                when(loader.isModLoaded("tightfire")).thenReturn(false);
                TightFire.apply(false);
                assertTrue(TightFire.installed());
                assertCalls(render, () -> FireCompat.redrawWorld(mc));
            }
        }
    }
}
