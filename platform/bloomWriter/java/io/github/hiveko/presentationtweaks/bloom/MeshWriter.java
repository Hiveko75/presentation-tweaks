package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.caffeinemc.mods.sodium.api.vertex.buffer.VertexBufferWriter;
import org.lwjgl.system.MemoryStack;

/**
 * Sodium's writer for whole models. The names vary by Minecraft and Sodium version. For example, 0.8.14
 * on 1.21.1 and 0.9.4 on 26.2 use {@code sodium$push}. From 0.9.3 on 26.3 both methods have the prefix.
 * Resolve each name independently once and use the exact vertex format for this target.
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
                                MethodType.methodType(void.class, MemoryStack.class, long.class, int.class, MeshLayout.TYPE));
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
            PUSH.invokeExact(writer, stack, pointer, count, MeshLayout.FORMAT);
        } catch (RuntimeException | Error error) {
            throw error;
        } catch (Throwable checked) {
            throw new IllegalStateException(checked);
        }
    }

    static boolean entityFormat(MeshData.DrawState state) { return state.format() == MeshLayout.FORMAT; }
}
