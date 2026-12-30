package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.caffeinemc.mods.sodium.api.vertex.format.common.EntityVertex;

/** The buffer a mob model is recorded into ({@link BloomCreatureMarkMesh}): quads of the mob vertex format. */
final class MarkQuads {
    private MarkQuads() {}

    static BufferBuilder buffer(ByteBufferBuilder storage) {
        return new BufferBuilder(storage, VertexFormat.Mode.QUADS, EntityVertex.FORMAT);
    }

    static boolean quads(MeshData.DrawState state) {
        return state.mode() == VertexFormat.Mode.QUADS;
    }
}
