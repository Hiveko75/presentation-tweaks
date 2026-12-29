package io.github.hiveko.presentationtweaks.skyfade;

import java.util.function.Function;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/** Each renderer uploads the same two meshes, but binds uniforms at different stages of the pass. */
final class HorizonMesh<B> {
    private static final float RADIUS = 50f;
    private B band;
    private B bowl;

    interface Draw<P, B> {
        void fans(P pass, B buffer, int count, int vertices, Matrix4f transform, Vector4f colour);
    }

    void prepare(Function<Boolean, B> upload) {
        if (band == null) band = upload.apply(true);
        if (bowl == null) bowl = upload.apply(false);
    }

    <P> void draw(P pass, Matrix4f view, Draw<P, B> draw) {
        var base = view.scale(RADIUS);
        var colour = SkyExtras.colour();
        int segments = HorizonGeometry.SEGMENTS;
        draw.fans(pass, band, segments * HorizonGeometry.ROWS, 4, SkyExtras.bandTransform(base), colour);
        draw.fans(pass, bowl, 1, segments + 2, SkyExtras.bowlTransform(base), colour);
    }
}
