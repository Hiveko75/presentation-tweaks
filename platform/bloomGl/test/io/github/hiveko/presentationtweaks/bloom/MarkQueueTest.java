package io.github.hiveko.presentationtweaks.bloom;

import static io.github.hiveko.presentationtweaks.StaticCalls.assertCalls;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import io.github.hiveko.presentationtweaks.mixin.bloom.BloomCreatureFeatureMixin;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.OutlineBufferSource;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** Marks that were dropped before they were drawn must not come back in the next draw. With the game's own storage. */
class MarkQueueTest {
    private static final VertexFormat FORMAT = DefaultVertexFormat.POSITION_COLOR;

    /** For each draw: where its vertices are; then the size of its data in vertices. */
    private final List<List<Float>> drawn = new ArrayList<>();
    private final MultiBufferSource.BufferSource source = mock(MultiBufferSource.BufferSource.class);
    private final RenderType type = type();
    /** The next draw fails and leaves its mesh open. */
    private boolean interrupt = false;

    @AfterEach
    void empty() { MarkQueue.clear(); }

    @Test
    void whatWasDroppedIsNotDrawnLater() {
        quad(MarkQueue.buffer(source, type), 100);
        MarkQueue.clear();
        assertNextIsClean(source);
    }

    @Test
    void aHalfWrittenFaceIsDroppedToo() {
        VertexConsumer marks = MarkQueue.buffer(source, type);
        quad(marks, 100);
        marks.addVertex(104, 0, 0);
        MarkQueue.clear();
        assertNextIsClean(source);
    }

    @Test
    void creatureAndItemShareTheMainSourceRegardlessOfOrder() throws Throwable {
        var owner = BloomCreatureFeatureMixin.class;
        var mark = MethodHandles.privateLookupIn(owner, MethodHandles.lookup()).findVirtual(owner, "pt$mark",
                MethodType.methodType(void.class, ModelFeatureRenderer.class, SubmitNodeStorage.ModelSubmit.class,
                        RenderType.class, VertexConsumer.class, OutlineBufferSource.class, MultiBufferSource.BufferSource.class,
                        Operation.class, MultiBufferSource.BufferSource.class)).bindTo(new BloomCreatureFeatureMixin() {});
        var submit = mock(SubmitNodeStorage.ModelSubmit.class);
        var overlay = mock(MultiBufferSource.BufferSource.class);
        var creature = type();
        List<Object> calls = new ArrayList<>();
        Operation<Void> original = args -> {
            calls.add(args[1]);
            assertEquals(overlay, args[5]);
            return null;
        };
        try (var glow = mockStatic(BloomCreatureGlow.class)) {
            glow.when(BloomCreatureGlow::on).thenReturn(true);
            glow.when(() -> BloomCreatureGlow.markType(null, null)).thenReturn(creature);
            glow.when(() -> BloomCreatureGlow.record(null, null, 0, 0, 0)).thenReturn(true);
            glow.when(() -> BloomCreatureGlow.copyTo(any())).thenAnswer(call -> {
                quad(call.getArgument(0), 10);
                return null;
            });
            var mob = List.of(10f, 11f, 12f, 13f, 4f);
            var item = List.of(1f, 2f, 3f, 4f, 4f);
            for (boolean first : new boolean[] {true, false}) {
                drawn.clear();
                if (first) quad(MarkQueue.buffer(source, type), 1);
                mark.invoke(null, submit, null, null, null, overlay, original, source);
                if (!first) quad(MarkQueue.buffer(source, type), 1);
                drawAfter(overlay, true);
                assertEquals(List.of(), drawn);
                drawAfter(source, true);
                assertEquals(first ? List.of(item, mob) : List.of(mob, item), drawn);
            }
            assertEquals(List.of(submit, submit), calls);
            assertCalls(glow, BloomCreatureGlow::discard, times(2));
        }
    }

    @Test
    void anotherBufferSourceDropsTheMarksOfTheFirst() {
        for (boolean half : new boolean[] {false, true}) {
            VertexConsumer marks = MarkQueue.buffer(source, type);
            quad(marks, 100);
            if (half) marks.addVertex(104, 0, 0);
            assertNextIsClean(mock(MultiBufferSource.BufferSource.class));
        }
    }

    /** A half-written face: the mesh is refused before the storage hands anything out. The other marks are drawn. */
    @Test
    void aMeshThatCannotBeMadeLeavesNothingBehind() {
        VertexConsumer marks = MarkQueue.buffer(source, type);
        quad(marks, 100);
        marks.addVertex(104, 0, 0);
        quad(MarkQueue.buffer(source, type()), 1);
        drawAfter(source, true, 1);
        assertEquals(List.of(List.of(1f, 2f, 3f, 4f, 4f)), drawn);
        assertNextIsClean(source);
    }

    /** The storage has handed its content out and nobody has given it back. */
    @Test
    void anInterruptedDrawLeavesNothingBehind() {
        quad(MarkQueue.buffer(source, type), 100);
        interrupt = true;
        drawAfter(source, true, 1);
        assertEquals(List.of(), drawn);
        assertNextIsClean(source);
    }

    @Test
    void marksOutsideTheWorldAreDropped() {
        quad(MarkQueue.buffer(source, type), 100);
        drawAfter(source, false);
        assertEquals(List.of(), drawn);
        assertNextIsClean(source);
    }

    private void assertNextIsClean(MultiBufferSource.BufferSource next) {
        for (int frame = 0; frame < 2; frame++) {
            drawn.clear();
            quad(MarkQueue.buffer(next, type), 1);
            drawAfter(next, true);
            assertEquals(List.of(List.of(1f, 2f, 3f, 4f, 4f)), drawn);
        }
    }

    private static void drawAfter(MultiBufferSource.BufferSource source, boolean world) { drawAfter(source, world, 0); }

    private static void drawAfter(MultiBufferSource.BufferSource source, boolean world, int failures) {
        try (var items = mockStatic(BloomItemGlow.class)) {
            items.when(BloomItemGlow::inWorld).thenReturn(world);
            MarkQueue.drawAfter(source);
            assertCalls(items, () -> BloomItemGlow.failed(any()), times(failures));
        }
    }

    private static void quad(VertexConsumer marks, float x) {
        for (int i = 0; i < 4; i++) marks.addVertex(x + i, 0, 0).setColor(-1);
    }

    private RenderType type() {
        RenderType made = mock(RenderType.class);
        when(made.bufferSize()).thenReturn(1536);
        when(made.mode()).thenReturn(VertexFormat.Mode.QUADS);
        when(made.format()).thenReturn(FORMAT);
        doAnswer(call -> {
            if (interrupt) {
                interrupt = false;
                throw new IllegalStateException("interrupted");
            }
            try (MeshData mesh = call.getArgument(0)) {
                var data = mesh.vertexBuffer();
                List<Float> places = new ArrayList<>();
                for (int i = 0; i < mesh.drawState().vertexCount(); i++)
                    places.add(data.getFloat(data.position() + i * FORMAT.getVertexSize()));
                places.add(data.remaining() / (float) FORMAT.getVertexSize());
                drawn.add(places);
            }
            return null;
        }).when(made).draw(any());
        return made;
    }
}
