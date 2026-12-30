package io.github.hiveko.presentationtweaks.bloom;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

/** Two questions about light that the Minecraft versions answer in their own way. This is for 1.21.11. */
public final class PlaceLight {
    private PlaceLight() {}

    /** Whether the block asks to be drawn at full brightness, whatever the light there is. */
    public static boolean fullBright(BlockState state, BlockGetter level, BlockPos pos) {
        return state.emissiveRendering(level, pos);
    }

    /** Full block light and the real sky light of this place, packed as the game hands light on. */
    public static int glowing(ClientLevel level, BlockPos pos) {
        return LightTexture.pack(15, LightTexture.sky(LevelRenderer.getLightColor(level, pos)));
    }
}
