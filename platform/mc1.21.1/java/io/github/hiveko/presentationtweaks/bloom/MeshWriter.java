package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.caffeinemc.mods.sodium.api.vertex.buffer.VertexBufferWriter;
import net.caffeinemc.mods.sodium.api.vertex.format.common.EntityVertex;
import org.lwjgl.system.MemoryStack;

/**
 * Sodium's writer for whole models. Sodium 0.8.13 for Minecraft 1.21.1 calls its method {@code push}, 0.8.14 and
 * 0.8.15 call it {@code sodium$push}; a constant method handle costs the same as a plain call.
 */
final class MeshWriter {
    private static final MethodHandle TRY_OF = find(true, "tryOf", "sodium$tryOf");
    private static final MethodHandle PUSH = find(false, "push", "sodium$push");
    /** False if this Sodium has the two methods under neither name; then no mob is marked. */
    static final boolean FOUND = TRY_OF != null && PUSH != null;

    private MeshWriter() {}

    private static MethodHandle find(boolean tryOf, String... names) {
        MethodHandles.Lookup lookup = MethodHandles.publicLookup();
        for (String name : names) {
            try {
                return tryOf
                        ? lookup.findStatic(VertexBufferWriter.class, name, MethodType.methodType(VertexBufferWriter.class, VertexConsumer.class))
                        : lookup.findVirtual(VertexBufferWriter.class, name,
                                MethodType.methodType(void.class, MemoryStack.class, long.class, int.class, VertexFormat.class));
            } catch (NoSuchMethodException | IllegalAccessException otherName) {
                // the next name
            }
        }
        return null;
    }

    /** The writer of this consumer, or null if it has none. */
    static VertexBufferWriter of(VertexConsumer consumer) {
        if (!FOUND) return null;
        try {
            return (VertexBufferWriter) TRY_OF.invokeExact(consumer);
        } catch (RuntimeException | Error error) {
            throw error;
        } catch (Throwable checked) {
            throw new IllegalStateException(checked);
        }
    }

    static void push(VertexBufferWriter writer, MemoryStack stack, long pointer, int count) {
        try {
            PUSH.invokeExact(writer, stack, pointer, count, EntityVertex.FORMAT);
        } catch (RuntimeException | Error error) {
            throw error;
        } catch (Throwable checked) {
            throw new IllegalStateException(checked);
        }
    }

    static boolean entityFormat(MeshData.DrawState state) { return state.format() == EntityVertex.FORMAT; }
}
