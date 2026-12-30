package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayDeque;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;

/**
 * The marks of items and mobs on Minecraft 1.21.11 and 26.1, until they can be drawn.
 *
 * <p>These versions keep item faces in buffers that are drawn last, when the game ends all batches of its buffer
 * source. A mark put into the game's own shared buffer would be drawn before the item and then be painted over; and
 * asking the game for another buffer in the middle of a row of mobs would close the one the next mob is written to.
 * So the marks wait in buffers of this mod, one for each draw type, and are drawn right after the game has ended all
 * batches of the same source ({@code BloomMarkQueueMixin}): everything they belong to is in the picture then, and
 * its depth too. The place where the game asks for that is hooked, not the buffer source, because ImmediatelyFast puts
 * a buffer source of its own there.</p>
 *
 * <p>Render thread only. The storage is kept and used again.</p>
 */
public final class MarkQueue {
    private record Batch(ByteBufferBuilder storage, BufferBuilder builder) {}

    private static final Map<RenderType, Batch> OPEN = new LinkedHashMap<>();
    private static final ArrayDeque<ByteBufferBuilder> SPARE = new ArrayDeque<>();
    /** The buffer source whose end the waiting marks are drawn after. */
    private static MultiBufferSource.BufferSource owner = null;

    private MarkQueue() {}

    /** The buffer for the marks of this draw type, to be drawn when {@code source} has drawn everything. */
    public static VertexConsumer buffer(MultiBufferSource.BufferSource source, RenderType type) {
        if (owner != source) {
            clear();
            owner = source;
        }
        Batch batch = OPEN.get(type);
        if (batch == null) {
            ByteBufferBuilder storage = SPARE.isEmpty() ? new ByteBufferBuilder(type.bufferSize()) : SPARE.pop();
            batch = new Batch(storage, new BufferBuilder(storage, type.mode(), type.format()));
            OPEN.put(type, batch);
        }
        return batch.builder();
    }

    /** The game has just drawn everything that was in this buffer source. */
    public static void drawAfter(MultiBufferSource.BufferSource source) {
        if (owner != source) return;
        try {
            // outside the world there is no picture that can take a mark
            if (BloomItemGlow.inWorld()) OPEN.forEach(MarkQueue::draw);
        } finally {
            clear();
        }
    }

    private static void draw(RenderType type, Batch batch) {
        try {
            MeshData mesh = batch.builder().build();
            // closes the mesh; leaves the draw out if its pipeline is not there (BloomMarkDrawMixin)
            if (mesh != null) type.draw(mesh);
        } catch (RuntimeException failure) {
            if (type.pipeline() instanceof BloomCreaturePipeline) BloomCreatureGlow.failed(failure);
            else BloomItemGlow.failed(failure);
        }
    }

    /** Everything that waits is dropped, also a face that was only half written. */
    public static void clear() {
        owner = null;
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
