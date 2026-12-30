package io.github.hiveko.presentationtweaks.bloom;

import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import net.caffeinemc.mods.sodium.client.world.LevelSlice;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.BaseTorchBlock;
import net.minecraft.world.level.block.MagmaBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Worker-local block properties, independent of Sodium's version-specific quad and material types. */
public final class BlockGlow {
    public static final int TAG = 1;
    public static final int TORCH = 2;
    public static final int FULL_BRIGHT = 4;
    private static final int EMITTING = 8;
    private static final int MAGMA = 16;

    private BlockGlow() {}

    /** Computed once per model. The inactive path never reads the state or the level. */
    public static int flags(BlockState state, LevelSlice level, BlockPos pos) {
        if (!BloomPass.meshTagging()) return 0;
        int flags = TAG;
        if (state.getLightEmission() > 0) {
            flags |= EMITTING;
            var block = state.getBlock();
            // A pack can rename a lit torch's texture. Mark it by block so the shader can pick out the bright texels.
            if (block instanceof BaseTorchBlock) flags |= TORCH;
            if (block instanceof MagmaBlock) flags |= MAGMA;
        }
        if (PlaceLight.fullBright(state, level, pos)) flags |= FULL_BRIGHT;
        return flags;
    }

    public static int mark(int flags, boolean emissive, TextureAtlasSprite sprite) {
        boolean emitting = (flags & EMITTING) != 0;
        if (!emissive && !emitting) return 0;
        var name = sprite == null ? null : sprite.contents().name();
        return BloomFaceRules.mark(emissive, emitting, (flags & TORCH) != 0, (flags & MAGMA) != 0,
                name == null ? null : name.getNamespace(), name == null ? null : name.getPath());
    }

    /** Sodium's four corner lights before an emissive overlay replaces them with full brightness. */
    public static int corners(int[] light) {
        int sky = 0;
        for (int vertex = 0; vertex < 4; vertex++) sky = Math.max(sky, (light[vertex] >> 20) & 0xF);
        return (sky + 2) / 5;
    }

    /** Magma has no light inside. A sensor can have light inside but face a wall. Use the brighter side. */
    public static int outside(LevelSlice level, BlockPos pos, Direction face, BlockPos.MutableBlockPos scratch) {
        scratch.setWithOffset(pos, face);
        int sky = Math.max(level.getBrightness(LightLayer.SKY, pos), level.getBrightness(LightLayer.SKY, scratch));
        return (sky + 2) / 5;
    }
}
