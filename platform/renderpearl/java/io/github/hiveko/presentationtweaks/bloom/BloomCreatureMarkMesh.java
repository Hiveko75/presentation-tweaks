package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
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
 * <p>The storage is one growing block of memory, used again for every model and given back when the resources are
 * loaded again or a model failed. Render thread only.</p>
 */
public final class BloomCreatureMarkMesh {
    // A single render-thread workspace. No allocation or locking for ownership on each draw.
    private static final BloomCreatureMarkMesh WORKSPACE = new BloomCreatureMarkMesh();

    private ByteBufferBuilder storage;
    /** The builder a model is being drawn into right now, or null. */
    private BufferBuilder open;
    /** A finished, checked model waiting to be copied on, or null. */
    private MeshData mesh;
    /** Whether Sodium's writer is there for a buffer of this kind; null until asked. */
    private Boolean supported;

    private BloomCreatureMarkMesh() {}

    /**
     * A fresh buffer for one model. Null if one is still open (a model drawn from inside another's drawing), if a
     * finished one still waits to be copied on (it keeps its place until {@link #copyTo} or {@link #discard}), or if
     * Sodium's writer is not there for it; {@link #supported} tells the last case apart.
     */
    public static VertexConsumer begin() {
        return WORKSPACE.start();
    }

    private VertexConsumer start() {
        if (open != null || mesh != null || Boolean.FALSE.equals(supported)) return null;
        if (storage == null) storage = new ByteBufferBuilder(EntityVertex.STRIDE * 4 * 256);
        BufferBuilder builder = new BufferBuilder(storage, PrimitiveTopology.QUADS, DefaultVertexFormat.ENTITY);
        if (supported == null) supported = MeshWriter.of(builder) != null;
        if (!supported) {
            clear();
            return null;
        }
        open = builder;
        return builder;
    }

    /** False once it is known that Sodium's writer is not there. */
    public static boolean supported() {
        return !Boolean.FALSE.equals(WORKSPACE.supported);
    }

    /**
     * The model came through: builds its mesh and checks it. True if it is whole quads of the mob vertex format
     * with the size they must have; otherwise it is thrown away.
     */
    public static boolean finish() {
        return WORKSPACE.build();
    }

    private boolean build() {
        BufferBuilder builder = open;
        open = null;
        if (builder == null) return false;
        // throws for a vertex that was started and not finished; the caller then abandons
        MeshData built = builder.build();
        if (built == null) return false;
        MeshData.DrawState state = built.drawState();
        ByteBuffer data = built.vertexBuffer();
        int count = state.vertexCount();
        if (count <= 0 || count % 4 != 0 || state.primitiveTopology() != PrimitiveTopology.QUADS || !MeshWriter.entityFormat(state)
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
        return WORKSPACE.write(destination);
    }

    private boolean write(VertexConsumer destination) {
        MeshData built = mesh;
        mesh = null;
        if (built == null) return true;
        try {
            VertexBufferWriter writer = MeshWriter.of(destination);
            if (writer == null) return false;
            try (MemoryStack stack = MemoryStack.stackPush()) {
                MeshWriter.push(writer, stack, MemoryUtil.memAddress(built.vertexBuffer()), built.drawState().vertexCount());
            }
            return true;
        } finally {
            built.close();
        }
    }

    /** Lets go of a finished model that was not copied on. Nothing to do after a copy. */
    public static void discard() {
        WORKSPACE.release();
    }

    private void release() {
        MeshData finished = mesh;
        mesh = null;
        if (finished != null) finished.close();
    }

    /**
     * After a model that failed, and when the resources are loaded again: everything is given back, also what a
     * failed model had written so far. The next model gets new storage.
     */
    public static void abandon() {
        WORKSPACE.clear();
    }

    private void clear() {
        open = null;
        try {
            release();
        } finally {
            ByteBufferBuilder buffer = storage;
            storage = null;
            if (buffer != null) buffer.close();
        }
    }
}
