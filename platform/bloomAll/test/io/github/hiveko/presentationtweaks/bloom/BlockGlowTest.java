package io.github.hiveko.presentationtweaks.bloom;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import net.caffeinemc.mods.sodium.client.world.LevelSlice;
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
