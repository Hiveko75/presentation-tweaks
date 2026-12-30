package io.github.hiveko.presentationtweaks.fxaa;

import io.github.hiveko.presentationtweaks.bloom.BloomSettings;
import org.joml.Matrix4f;

/** The values the bloom's passes are given, the same on every Minecraft version. */
final class BloomValues {
    private BloomValues() {}

    /** The value block of every bloom pass. {@code inv} is the inverse of the projection the world was drawn with. */
    static float[] of(Matrix4f inv, boolean zeroToOne, int fxaaLevel) {
        return new float[] {
                // brightness (0 to 1; far lights are brighter by up to one stop in step with it), then
                // FXAA on, depth range, and how wide the glow reaches (0 to 1)
                BloomSettings.strength(), fxaaLevel == Fxaa.OFF ? 0f : 1f,
                zeroToOne ? 1f : 0f,
                BloomSettings.size(),
                inv.m00(), inv.m10(), inv.m20(), inv.m30(),
                inv.m01(), inv.m11(), inv.m21(), inv.m31(),
                inv.m02(), inv.m12(), inv.m22(), inv.m32(),
                inv.m03(), inv.m13(), inv.m23(), inv.m33(),
                // the dots of far lights on or off; the blur chain under test in the left and in the right half of
                // the screen (read by every glow pass); whether the two differ, for the line between them
                BloomSettings.distantLights() ? 1f : 0f, BloomSettings.filterLeft(), BloomSettings.filterRight(),
                BloomSettings.filterSplit() ? 1f : 0f
        };
    }
}
