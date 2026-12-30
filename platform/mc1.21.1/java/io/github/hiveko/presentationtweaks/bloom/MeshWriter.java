package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.caffeinemc.mods.sodium.api.vertex.buffer.VertexBufferWriter;
import net.caffeinemc.mods.sodium.api.vertex.format.common.EntityVertex;
import org.lwjgl.system.MemoryStack;

/** Sodium's writer for whole models, under the names Sodium 0.8.13 for Minecraft 1.21.1 has. */
final class MeshWriter {
    private MeshWriter() {}

    /** The writer of this consumer, or null if it has none. */
    static VertexBufferWriter of(VertexConsumer consumer) { return VertexBufferWriter.tryOf(consumer); }

    static void push(VertexBufferWriter writer, MemoryStack stack, long pointer, int count) {
        writer.push(stack, pointer, count, EntityVertex.FORMAT);
    }

    static boolean entityFormat(MeshData.DrawState state) { return state.format() == EntityVertex.FORMAT; }
}
