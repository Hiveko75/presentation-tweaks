package io.github.hiveko.presentationtweaks.fire;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.lang.invoke.MethodHandles;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import org.junit.jupiter.api.Test;

class FireOffsetTest {
    private static class Renderer {
        private Object level;
    }

    @Test
    void acceptsAnInheritedBlockGetterAndStopsTrustingUnrelatedWorldTypes() throws ReflectiveOperationException {
        Renderer renderer = new Renderer() {};
        var world = mock(BlockGetter.class);
        try (var fabric = mockStatic(FabricLoader.class)) {
            var loader = mock(FabricLoader.class);
            fabric.when(FabricLoader::getInstance).thenReturn(loader);
            assertNull(RendererWorld.of(renderer));
            renderer.level = world;
            assertSame(world, RendererWorld.of(renderer));
            renderer.level = new Object();
            assertNull(RendererWorld.of(renderer));
            renderer.level = world;
            assertNull(RendererWorld.of(renderer));

            var lookup = MethodHandles.privateLookupIn(RendererWorld.class, MethodHandles.lookup());
            var failed = lookup.findStaticVarHandle(RendererWorld.class, "failed", boolean.class);
            var getter = lookup.findStaticVarHandle(RendererWorld.class, "getter", java.lang.invoke.MethodHandle.class);
            failed.set(false);
            assertNull(RendererWorld.of(new Object()));
            assertTrue((boolean) failed.get());
            failed.set(false);
            getter.set(null);
            assertNull(RendererWorld.of(new Object()));
            assertTrue((boolean) failed.get());
        }
    }

    @Test
    void matchesTheNearestFaceAndLeavesOpposingWallsCentered() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var loader = mock(FabricLoader.class);
        var world = mock(BlockGetter.class);
        var pos = BlockPos.ZERO;
        var fire = Blocks.FIRE.defaultBlockState();
        var block = mock(BlockState.class);
        var shape = Shapes.box(0.125, 0.25, 0.375, 0.875, 0.75, 0.625);
        when(world.getBlockState(any())).thenReturn(block);
        when(block.getShape(eq(world), any())).thenReturn(shape);
        try (var fabric = mockStatic(FabricLoader.class)) {
            fabric.when(FabricLoader::getInstance).thenReturn(loader);
            assertFalse(TightFire.installed());
            assertFalse(TightFire.shifts(fire));
            assertTrue(TightFire.chunksKeepGameHeight());
            assertEquals(new Vec3(0, -0.25, 0), TightFire.offsetFromRenderer(fire, world, pos));
            assertFalse(TightFire.chunksKeepGameHeight());
            for (int mask = 0; mask < 32; mask++) {
                boolean n = (mask & 1) != 0;
                boolean s = (mask & 2) != 0;
                boolean e = (mask & 4) != 0;
                boolean w = (mask & 8) != 0;
                boolean up = (mask & 16) != 0;
                var state = fire.setValue(FireBlock.NORTH, n).setValue(FireBlock.SOUTH, s)
                        .setValue(FireBlock.EAST, e).setValue(FireBlock.WEST, w).setValue(FireBlock.UP, up);
                var shift = TightFire.offset(state, world, pos);
                assertEquals(e == w ? 0 : e ? 0.125 : -0.125, shift.x);
                assertEquals(n == s ? 0 : n ? -0.375 : 0.375, shift.z);
                assertEquals((mask & 15) != 0 ? 0 : up ? 0.25 : -0.25, shift.y);
            }
            var lookup = MethodHandles.privateLookupIn(TightFire.class, MethodHandles.lookup());
            var installed = lookup.findStaticVarHandle(TightFire.class, "installed", boolean.class);
            installed.set(true);
            try {
                assertTrue(TightFire.shifts(fire));
                assertFalse(TightFire.shifts(Blocks.STONE.defaultBlockState()));
                assertSame(Shapes.empty(), TightFire.outline(Shapes.empty(), fire, world, pos));
                assertEquals(0, TightFire.outline(shape, fire, world, pos).min(net.minecraft.core.Direction.Axis.Y));
                when(block.getShape(eq(world), any())).thenReturn(Shapes.block(), Shapes.empty(),
                        Shapes.box(0, 0, 0, 1, 0.99999, 1));
                assertSame(shape, TightFire.outline(shape, fire, world, pos));
                assertSame(Vec3.ZERO, TightFire.offset(fire, world, pos));
                assertSame(Vec3.ZERO, TightFire.offset(fire, world, pos));
                var air = Blocks.AIR.defaultBlockState();
                when(world.getBlockState(any())).thenReturn(air, fire);
                assertSame(Vec3.ZERO, TightFire.offset(fire, world, pos));
                assertSame(Vec3.ZERO, TightFire.offset(fire, world, pos));
            } finally {
                installed.set(false);
            }
            var mc = mock(Minecraft.class);
            try (var client = mockStatic(Minecraft.class)) {
                client.when(Minecraft::getInstance).thenReturn(mc);
                when(mc.isSameThread()).thenReturn(false, false, true);
                for (int i = 0; i < 3; i++) assertSame(Vec3.ZERO, TightFire.offsetWithoutWorld(fire, pos));
            }
        }
    }
}
