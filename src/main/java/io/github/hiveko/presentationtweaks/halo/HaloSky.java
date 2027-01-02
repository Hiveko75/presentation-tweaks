package io.github.hiveko.presentationtweaks.halo;

import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * What the halo needs to know of the sky of one frame, the same on every Minecraft version.
 *
 * @param sunAngle    how far the sun has turned from straight above, in radians, as the game turns it
 * @param moonAngle   the same for the moon
 * @param clear       1 in clear weather, 0 in full rain: how visible the game draws the sun and the moon
 * @param moonLight   how much of the moon is lit, 0 (new moon) to 1 (full moon)
 * @param orientation the camera's turn
 * @param eye         where the camera is
 */
public record HaloSky(float sunAngle, float moonAngle, float clear, float moonLight, Quaternionf orientation, Vec3 eye) {
    /** The lit part of the moon for the game's eight phases, 0 the full moon and 4 the new moon. */
    public static float moonLight(int phase) {
        return Math.abs(Math.floorMod(phase, 8) - 4) / 4f;
    }
}
