package io.github.hiveko.presentationtweaks.bloom;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import io.github.hiveko.presentationtweaks.mixin.bloom.BloomQuadMixin;
import java.lang.invoke.MethodHandles;
import java.util.Arrays;
import net.caffeinemc.mods.sodium.client.world.LevelSlice;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.Test;

class BlockGlowTest {

    @Test
    void classifiesModelsAndUsesTheBrighterSideOfFullBrightFaces() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var level = mock(LevelSlice.class);
        var pos = new BlockPos(4, -12, 8);
        var cursor = new BlockPos.MutableBlockPos();
        try (var pass = mockStatic(BloomPass.class)) {
            assertEquals(0, BlockGlow.flags(null, null, null));
            pass.when(BloomPass::meshTagging).thenReturn(true);
            int stone = BlockGlow.flags(Blocks.STONE.defaultBlockState(), level, pos);
            assertEquals(BlockGlow.TAG, stone);
            assertEquals(0, BlockGlow.mark(stone, false, null));
            int torch = BlockGlow.flags(Blocks.TORCH.defaultBlockState(), level, pos);
            assertNotEquals(0, torch & BlockGlow.TORCH);
            var sprite = mock(TextureAtlasSprite.class, RETURNS_DEEP_STUBS);
            var name = sprite.contents().name();
            when(name.getNamespace()).thenReturn("pack");
            when(name.getPath()).thenReturn("block/renamed_torch");
            assertEquals(0x60, BlockGlow.mark(torch, false, sprite));
            assertEquals(0x80 | BloomFaceRules.WITH_SKY, BlockGlow.mark(torch, true, sprite));
            int magma = BlockGlow.flags(Blocks.MAGMA_BLOCK.defaultBlockState(), level, pos);
            assertNotEquals(0, magma & BlockGlow.FULL_BRIGHT);
            assertEquals(0, magma & BlockGlow.TORCH);
            when(name.getPath()).thenReturn("block/magma");
            assertEquals(0, BlockGlow.mark(magma, false, sprite));
            when(name.getNamespace()).thenReturn("minecraft");
            assertEquals(0xE0 | BloomFaceRules.WITH_SKY, BlockGlow.mark(magma, false, sprite));
            when(level.getBrightness(LightLayer.SKY, pos)).thenReturn(6);
            when(level.getBrightness(LightLayer.SKY, pos.above())).thenReturn(15);
            assertEquals(3, BlockGlow.outside(level, pos, Direction.UP, cursor));
            assertEquals(1, BlockGlow.outside(level, pos, Direction.DOWN, cursor));
            assertEquals(pos.below(), cursor);
        }
    }

    @Test
    void fullBrightQuadWithoutFaceHintsUsesItsGeometry() throws Throwable {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var owner = BloomQuadMixin.class;
        var lookup = MethodHandles.privateLookupIn(owner, MethodHandles.lookup());
        var renderer = mock(owner);
        var level = mock(LevelSlice.class);
        var pos = new BlockPos(4, -12, 8);
        lookup.findVarHandle(owner, "slice", LevelSlice.class).set(renderer, level);
        lookup.findVarHandle(owner, "pos", BlockPos.class).set(renderer, pos);
        lookup.findVarHandle(owner, "pt$flags", int.class).set(renderer, BlockGlow.FULL_BRIGHT);
        // Sodium 0.8.13 and the later versions use different quad classes.
        var step = Arrays.stream(owner.getDeclaredMethods()).filter(m -> m.getName().equals("pt$skyStep"))
                .findFirst().orElseThrow();
        var quad = mock(step.getParameterTypes()[0], call -> switch (call.getMethod().getName()) {
            case "lightFace" -> Direction.NORTH;
            case "faceNormal" -> new org.joml.Vector3f(0, 0, -1);
            default -> null;
        });
        var sky = lookup.unreflect(step).bindTo(renderer);
        assertEquals(0, (int) sky.invoke(quad));
        when(level.getBrightness(LightLayer.SKY, pos.north())).thenReturn(15);
        assertEquals(3, (int) sky.invoke(quad));
    }

    @Test
    void puffUsesRawSkyBrightnessEvenOnAnEmissiveBlock() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var level = mock(ClientLevel.class);
        var pos = new BlockPos(4, -12, 8);
        when(level.getBrightness(LightLayer.SKY, pos)).thenReturn(0, 6, 15);
        for (int sky : new int[] {0, 6, 15}) {
            assertEquals(240 | (sky << 20), PlaceLight.glowing(level, pos));
        }
    }

    @Test
    void ignoresBlockLightWhenQuantizingSkyAtEveryStepBoundary() {
        int[] expected = {0, 0, 0, 1, 1, 1, 1, 1, 2, 2, 2, 2, 2, 3, 3, 3};
        for (int sky = 0; sky < expected.length; sky++) {
            for (int corner = 0; corner < 4; corner++) {
                int[] light = {240, 240, 240, 240};
                light[corner] |= sky << 20;
                assertEquals(expected[sky], BlockGlow.corners(light));
            }
        }
    }
}
