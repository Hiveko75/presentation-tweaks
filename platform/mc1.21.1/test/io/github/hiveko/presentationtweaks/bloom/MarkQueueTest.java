package io.github.hiveko.presentationtweaks.bloom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Marks that were dropped, or belong to a glow that failed, must not be drawn. With the game's own storage. */
class MarkQueueTest {
    private static final VertexFormat FORMAT = DefaultVertexFormat.POSITION_COLOR;

    /** For each draw: where its vertices are; then the size of its data in vertices. */
    private final List<List<Float>> drawn = new ArrayList<>();
    private final MarkType item = type();
    private final MarkType frame = type();
    /** The next draw fails. */
    private boolean interrupt = false;

    @BeforeAll
    static void game() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @AfterEach
    void empty() { MarkQueue.clear(); }

    @Test
    void whatWasDroppedIsNotDrawnLater() {
        for (boolean half : new boolean[] {false, true}) {
            VertexConsumer marks = MarkQueue.buffer(item);
            quad(marks, 100);
            if (half) marks.addVertex(104, 0, 0);
            MarkQueue.clear();
            assertNextIsClean();
        }
    }

    @Test
    void marksOutsideTheWorldAreDropped() {
        quad(MarkQueue.buffer(item), 100);
        draw(false, false, false);
        assertEquals(List.of(), drawn);
        assertNextIsClean();
    }

    @Test
    void aFrameThatFailedIsNotDrawnAndTheItemsAre() {
        for (boolean half : new boolean[] {false, true}) {
            drawn.clear();
            quad(MarkQueue.buffer(frame), 100);
            if (half) MarkQueue.buffer(frame).addVertex(104, 0, 0);
            quad(MarkQueue.buffer(item), 1);
            draw(true, true, false);
            assertEquals(List.of(List.of(1f, 2f, 3f, 4f, 4f)), drawn);
            assertNextIsClean();
        }

        drawn.clear();
        quad(MarkQueue.buffer(frame), 100);
        draw(true, false, false);
        assertEquals(List.of(List.of(100f, 101f, 102f, 103f, 4f)), drawn);
    }

    @Test
    void afterAnItemFailureNeitherIsDrawn() {
        quad(MarkQueue.buffer(frame), 100);
        quad(MarkQueue.buffer(item), 1);
        draw(true, true, true);
        assertEquals(List.of(), drawn);
    }

    /** A half-written face: the mesh is refused before the storage hands anything out. The other marks are drawn. */
    @Test
    void aMeshThatCannotBeMadeLeavesNothingBehind() {
        quad(MarkQueue.buffer(item), 100);
        MarkQueue.buffer(item).addVertex(104, 0, 0);
        quad(MarkQueue.buffer(type()), 1);
        draw(true, false, false, 1);
        assertEquals(List.of(List.of(1f, 2f, 3f, 4f, 4f)), drawn);
        assertNextIsClean();
    }

    @Test
    void anInterruptedDrawLeavesNothingBehind() {
        quad(MarkQueue.buffer(item), 100);
        interrupt = true;
        draw(true, false, false, 1);
        assertEquals(List.of(), drawn);
        assertNextIsClean();
    }

    private void assertNextIsClean() {
        for (int next = 0; next < 2; next++) {
            drawn.clear();
            quad(MarkQueue.buffer(item), 1);
            draw(true, false, false);
            assertEquals(List.of(List.of(1f, 2f, 3f, 4f, 4f)), drawn);
        }
    }

    private void draw(boolean world, boolean frameFailure, boolean failure) { draw(world, frameFailure, failure, 0); }

    private void draw(boolean world, boolean frameFailure, boolean failure, int failures) {
        try (var items = mockStatic(BloomItemGlow.class); var system = mockStatic(RenderSystem.class);
             var uploader = mockStatic(BufferUploader.class)) {
            items.when(BloomItemGlow::inWorld).thenReturn(world);
            items.when(BloomItemGlow::frameFailure).thenReturn(frameFailure || failure);
            items.when(BloomItemGlow::failure).thenReturn(failure);
            items.when(() -> BloomItemGlow.isFrame(any())).thenAnswer(call -> call.getArgument(0) == frame);
            uploader.when(() -> BufferUploader.drawWithShader(any())).thenAnswer(call -> {
                if (interrupt) {
                    interrupt = false;
                    throw new IllegalStateException("interrupted");
                }
                MeshData mesh = call.getArgument(0);
                var data = mesh.vertexBuffer();
                List<Float> places = new ArrayList<>();
                for (int i = 0; i < mesh.drawState().vertexCount(); i++)
                    places.add(data.getFloat(data.position() + i * FORMAT.getVertexSize()));
                places.add(data.remaining() / (float) FORMAT.getVertexSize());
                drawn.add(places);
                return null;
            });
            MarkQueue.draw();
            items.verify(() -> BloomItemGlow.failed(any()), times(failures));
        }
    }

    private static void quad(VertexConsumer marks, float x) {
        for (int i = 0; i < 4; i++) marks.addVertex(x + i, 0, 0).setColor(-1);
    }

    private static MarkType type() {
        MarkType made = mock(MarkType.class);
        when(made.bufferSize()).thenReturn(1536);
        when(made.mode()).thenReturn(VertexFormat.Mode.QUADS);
        when(made.format()).thenReturn(FORMAT);
        return made;
    }
}
