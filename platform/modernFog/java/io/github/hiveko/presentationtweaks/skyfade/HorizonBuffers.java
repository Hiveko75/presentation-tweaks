package io.github.hiveko.presentationtweaks.skyfade;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import java.nio.ByteBuffer;
import java.util.function.BiFunction;
import java.util.function.Function;
import net.minecraft.util.ARGB;

/** Both graphics APIs take ownership of a copy before the temporary mesh closes. */
final class HorizonBuffers {
    private HorizonBuffers() {}

    static <T> T upload(boolean band, Function<ByteBufferBuilder, BufferBuilder> factory,
                        BiFunction<String, ByteBuffer, T> upload) {
        int count = band ? HorizonGeometry.ROWS * HorizonGeometry.SEGMENTS * 4 : HorizonGeometry.SEGMENTS + 2;
        try (ByteBufferBuilder bytes = ByteBufferBuilder.exactlySized(count * DefaultVertexFormat.POSITION_COLOR.getVertexSize())) {
            BufferBuilder builder = factory.apply(bytes);
            HorizonGeometry.Vertex vertex = (x, y, z, opacity) -> builder.addVertex(x, y, z).setColor(ARGB.white(opacity));
            if (band) HorizonGeometry.band(vertex);
            else HorizonGeometry.bowl(vertex);
            try (MeshData mesh = builder.buildOrThrow()) {
                return upload.apply(band ? "Sky Fade band down" : "Sky Fade bowl", mesh.vertexBuffer());
            }
        }
    }
}
