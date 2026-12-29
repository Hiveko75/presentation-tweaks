package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.caffeinemc.mods.sodium.api.vertex.buffer.VertexBufferWriter;
import org.lwjgl.system.MemoryStack;

final class MeshWriter {
    private MeshWriter() {}

    static VertexBufferWriter of(VertexConsumer consumer) {
        return VertexBufferWriter.sodium$tryOf(consumer);
    }

    static void push(VertexBufferWriter writer, MemoryStack stack, long pointer, int count) {
        writer.sodium$push(stack, pointer, count, DefaultVertexFormat.ENTITY);
    }

    static boolean entityFormat(MeshData.DrawState state) {
        // This API only carries topology and count. The builder fixes the entity format.
        return true;
    }
}
