package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayDeque;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.renderer.ShaderInstance;

/**
 * The marks of items and mobs on Minecraft 1.21.1, until they can be drawn.
 *
 * <p>The game keeps the faces of items and mobs in buffers that are drawn late, when it ends all batches of its buffer
 * source. A mark put into the game's own shared buffer would be drawn before the item and then be painted over; and
 * asking the game for another buffer in the middle of a row of mobs would close the one the next mob is written to.
 * So the marks wait in buffers of this mod, one for each draw type, and are drawn right after the game has ended all
 * batches ({@code BloomMarkQueueMixin}): everything they belong to is in the picture then, and its depth too. The place
 * where the game asks for that is hooked, not the buffer source, because ImmediatelyFast and Iris each put a buffer
 * source of their own there.</p>
 *
 * <p>Render thread only. The storage is kept and used again.</p>
 */
public final class MarkQueue {
    private record Batch(ByteBufferBuilder storage, BufferBuilder builder) {}

    private static final Map<MarkType, Batch> OPEN = new LinkedHashMap<>();
    private static final ArrayDeque<ByteBufferBuilder> SPARE = new ArrayDeque<>();

    private MarkQueue() {}

    /** The buffer for the marks of this draw type. */
    static VertexConsumer buffer(MarkType type) {
        Batch batch = OPEN.get(type);
        if (batch == null) {
            ByteBufferBuilder storage = SPARE.isEmpty() ? new ByteBufferBuilder(type.bufferSize()) : SPARE.pop();
            batch = new Batch(storage, new BufferBuilder(storage, type.mode(), type.format()));
            OPEN.put(type, batch);
        }
        return batch.builder();
    }

    /** The game has just drawn everything it had waiting. */
    public static void draw() {
        if (OPEN.isEmpty()) return;
        try {
            // outside the world there is no picture that can take a mark
            if (BloomItemGlow.inWorld()) OPEN.forEach(MarkQueue::draw);
        } finally {
            clear();
        }
    }

    private static void draw(MarkType type, Batch batch) {
        // before the mesh is made: a face that was only half written would fail there and take the item glow along
        if (failed(type)) return;
        try (MeshData mesh = batch.builder().build()) {
            if (mesh == null) return;
            ShaderInstance shader = type.shader();
            type.setupRenderState();
            try {
                RenderSystem.setShader(() -> shader);
                BufferUploader.drawWithShader(mesh);
            } finally {
                type.clearRenderState();
            }
        } catch (RuntimeException failure) {
            if (type.creature) BloomCreatureGlow.failed(failure);
            else BloomItemGlow.failed(failure);
        }
    }

    /** Whether the glow this draw belongs to has failed. A frame's backing that failed halfway has already written faces. */
    private static boolean failed(MarkType type) {
        if (type.creature) return BloomCreatureGlow.failure();
        return BloomItemGlow.isFrame(type) ? BloomItemGlow.frameFailure() : BloomItemGlow.failure();
    }

    /** Everything that waits is dropped, also a face that was only half written. */
    public static void clear() {
        for (Batch batch : OPEN.values()) {
            // discard() alone keeps what no mesh was built from, and the next batch would begin with it
            ByteBufferBuilder.Result unbuilt = batch.storage().build();
            if (unbuilt != null) unbuilt.close();
            batch.storage().discard();
            SPARE.push(batch.storage());
        }
        OPEN.clear();
    }
}
