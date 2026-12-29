package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.nio.ByteBuffer;
import net.caffeinemc.mods.sodium.api.vertex.buffer.VertexBufferWriter;
import net.caffeinemc.mods.sodium.api.vertex.format.common.EntityVertex;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

/**
 * Bloom: one mob model on its way into the mark draw (see {@link BloomCreatureGlow}).
 *
 * <p>The model is not drawn straight into the game's buffer a second time: a model that fails half-way would leave
 * a started vertex or half a face in a buffer the game is about to draw, and nothing can take that back. It is
 * drawn into a buffer of this mod first, and copied on only when it came through whole.</p>
 *
 * <p>That buffer is one of the game's own kind, a {@code BufferBuilder} for the mob vertex format, made here and
 * known to no other mod. Sodium draws a model's cubes its own fast way only into a buffer it can write to in bulk,
 * and for any other consumer it logs a line and leaves the game's slower code in place; a {@code BufferBuilder}
 * has that writer (Sodium's {@code BufferBuilderMixin}). The finished model is checked (whole quads, the size they
 * must have) and handed to the mark draw's buffer in one block through the same writer. Where a writer is not
 * there, nothing is drawn at all: there is no slower way round. (Until 29 December 2026 this was a plain list
 * of vertices, which took Sodium's slow path for every glowing mob; Codex's review 08b6a21c.)</p>
 *
 * <p>This jar runs with four Sodium builds for Minecraft 26.3, and the writer's two methods are named differently in
 * them: {@code tryOf} and {@code push} in 0.9.2 and 0.9.3-beta.1, {@code sodium$tryOf} and {@code sodium$push} from 0.9.3-beta.2
 * on (so in 0.9.3 and 0.9.4). They take the same arguments and do the same in all (the {@code BufferBuilder} side of
 * {@code push} is the same code in the four jars), so they are looked up by name once ({@link Writer}).</p>
 *
 * <p>The storage is one growing block of memory, used again for every model and given back when the resources are
 * loaded again or a model failed. Render thread only.</p>
 */
public final class BloomCreatureMarkMesh {
    private static ByteBufferBuilder storage;
    /** The builder a model is being drawn into right now, or null. */
    private static BufferBuilder open;
    /** A finished, checked model waiting to be copied on, or null. */
    private static MeshData mesh;
    /** Whether Sodium's writer is there for a buffer of this kind; null until asked. */
    private static Boolean supported;

    private BloomCreatureMarkMesh() {}

    /**
     * A fresh buffer for one model. Null if one is still open (a model drawn from inside another's drawing), if a
     * finished one still waits to be copied on (it keeps its place until {@link #copyTo} or {@link #discard}), or if
     * Sodium's writer is not there for it; {@link #supported} tells the last case apart.
     */
    public static VertexConsumer begin() {
        if (open != null || mesh != null || Boolean.FALSE.equals(supported)) return null;
        if (storage == null) storage = new ByteBufferBuilder(EntityVertex.STRIDE * 4 * 256);
        BufferBuilder builder = new BufferBuilder(storage, PrimitiveTopology.QUADS, DefaultVertexFormat.ENTITY);
        if (supported == null) supported = Writer.FOUND && Writer.of(builder) != null;
        if (!supported) {
            abandon();
            return null;
        }
        open = builder;
        return builder;
    }

    /** False once it is known that Sodium's writer is not there. */
    public static boolean supported() {
        return !Boolean.FALSE.equals(supported);
    }

    /**
     * The model came through: builds its mesh and checks it. True if it is whole quads of the mob vertex format
     * with the size they must have; otherwise it is thrown away.
     */
    public static boolean finish() {
        BufferBuilder builder = open;
        open = null;
        if (builder == null) return false;
        // throws for a vertex that was started and not finished; the caller then abandons
        MeshData built = builder.build();
        if (built == null) return false;
        MeshData.DrawState state = built.drawState();
        ByteBuffer data = built.vertexBuffer();
        int count = state.vertexCount();
        if (count <= 0 || count % 4 != 0 || state.primitiveTopology() != PrimitiveTopology.QUADS || state.format() != DefaultVertexFormat.ENTITY
                || data == null || data.remaining() != (long) count * EntityVertex.STRIDE) {
            built.close();
            return false;
        }
        mesh = built;
        return true;
    }

    /**
     * Copies the finished model into the mark draw's buffer, in one block, and lets it go. False, with nothing
     * written, if that buffer has no writer of Sodium's. True also when there is no finished model (it was given
     * back when the resources were loaded in between): that says nothing about the writer.
     */
    public static boolean copyTo(VertexConsumer destination) {
        MeshData built = mesh;
        mesh = null;
        if (built == null) return true;
        try {
            VertexBufferWriter writer = Writer.FOUND ? Writer.of(destination) : null;
            if (writer == null) return false;
            try (MemoryStack stack = MemoryStack.stackPush()) {
                Writer.push(writer, stack, MemoryUtil.memAddress(built.vertexBuffer()), built.drawState().vertexCount(), DefaultVertexFormat.ENTITY);
            }
            return true;
        } finally {
            built.close();
        }
    }

    /**
     * Sodium's bulk writer under the names of either build (see the class comment). In a class of its own, so that
     * nothing of Sodium is touched before a model is drawn: {@link #abandon} also runs when the resources are loaded.
     */
    private static final class Writer {
        private static final MethodHandle TRY_OF = find(true, "tryOf", "sodium$tryOf");
        private static final MethodHandle PUSH = find(false, "push", "sodium$push");
        /** False if this Sodium has the two methods under neither name; then no mob is marked. */
        static final boolean FOUND = TRY_OF != null && PUSH != null;

        private Writer() {}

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
            try {
                return (VertexBufferWriter) TRY_OF.invokeExact(consumer);
            } catch (RuntimeException | Error error) {
                throw error;
            } catch (Throwable checked) {
                throw new IllegalStateException(checked);
            }
        }

        static void push(VertexBufferWriter writer, MemoryStack stack, long pointer, int count, VertexFormat format) {
            try {
                PUSH.invokeExact(writer, stack, pointer, count, format);
            } catch (RuntimeException | Error error) {
                throw error;
            } catch (Throwable checked) {
                throw new IllegalStateException(checked);
            }
        }
    }

    /** Lets go of a finished model that was not copied on. Nothing to do after a copy. */
    public static void discard() {
        release();
    }

    private static void release() {
        if (mesh != null) {
            mesh.close();
            mesh = null;
        }
    }

    /**
     * After a model that failed, and when the resources are loaded again: everything is given back, also what a
     * failed model had written so far. The next model gets new storage.
     */
    public static void abandon() {
        open = null;
        try {
            release();
        } finally {
            if (storage != null) {
                storage.close();
                storage = null;
            }
        }
    }
}
