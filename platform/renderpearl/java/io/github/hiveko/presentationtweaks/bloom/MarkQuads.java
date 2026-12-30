package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;

/** The buffer a mob model is recorded into ({@link BloomCreatureMarkMesh}): quads of the mob vertex format. */
final class MarkQuads {
    private MarkQuads() {}

    static BufferBuilder buffer(ByteBufferBuilder storage) {
        return new BufferBuilder(storage, PrimitiveTopology.QUADS, DefaultVertexFormat.ENTITY);
    }

    static boolean quads(MeshData.DrawState state) {
        return state.primitiveTopology() == PrimitiveTopology.QUADS;
    }
}
