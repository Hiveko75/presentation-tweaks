package io.github.hiveko.presentationtweaks.bloom;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import java.nio.ByteBuffer;
import java.util.concurrent.atomic.AtomicInteger;
import net.caffeinemc.mods.sodium.api.vertex.buffer.VertexBufferWriter;
import net.caffeinemc.mods.sodium.api.vertex.format.common.EntityVertex;
import org.junit.jupiter.api.Test;

class MarkMeshTest {
    @Test
    void bulkWriterReceivesTheEntityVertexFormat() {
        var consumer = mock(VertexConsumer.class);
        assertNull(MeshWriter.of(consumer));
        var vertices = java.nio.ByteBuffer.allocateDirect(EntityVertex.STRIDE * 4);
        var calls = new AtomicInteger();
        var writer = mock(VertexBufferWriter.class, call -> {
            if (call.getMethod().getName().endsWith("push")) {
                assertEquals(4, (int) call.getArgument(2));
                assertSame(com.mojang.blaze3d.vertex.DefaultVertexFormat.ENTITY, call.getArgument(3));
                calls.incrementAndGet();
            }
            return RETURNS_DEFAULTS.answer(call);
        });
        try (var stack = org.lwjgl.system.MemoryStack.stackPush()) {
            MeshWriter.push(writer, stack, org.lwjgl.system.MemoryUtil.memAddress(vertices), 4);
        }
        assertEquals(1, calls.get());
    }

    @Test
    void writerFailuresReachTheCallerAndUnknownMethodsAreRejected() throws ReflectiveOperationException {
        var failure = new IllegalArgumentException("bad geometry");
        var writer = mock(VertexBufferWriter.class, call -> { throw failure; });
        try (var stack = org.lwjgl.system.MemoryStack.stackPush()) {
            assertSame(failure, assertThrows(IllegalArgumentException.class, () -> MeshWriter.push(writer, stack, 0, 0)));
        }
        var state = mock(MeshData.DrawState.class);
        var compatibility = java.util.Arrays.stream(MeshWriter.class.getDeclaredMethods())
                .filter(method -> method.getName().equals("find")).findFirst();
        if (compatibility.isPresent()) {
            var find = compatibility.get();
            find.setAccessible(true);
            assertNull(find.invoke(null, false, new String[]{"missing", "unknown"}));
            assertNull(find.invoke(null, true, new String[]{"missing"}));
            assertFalse(MeshWriter.entityFormat(state));
            when(MeshData.DrawState.class.getMethod("format").invoke(state))
                    .thenReturn(com.mojang.blaze3d.vertex.DefaultVertexFormat.ENTITY);
        }
        assertTrue(MeshWriter.entityFormat(state));
    }

    @Test
    void neverCopiesAPartialQuadAndAlwaysClosesTheTemporaryMesh() {
        var output = mock(VertexConsumer.class);
        var sink = mock(VertexBufferWriter.class);
        var writes = new AtomicInteger();
        try (var storage = mockConstruction(ByteBufferBuilder.class);
             var builders = mockConstruction(BufferBuilder.class);
             var writers = mockStatic(MeshWriter.class)) {
            writers.when(() -> MeshWriter.of(any(VertexConsumer.class))).thenReturn(sink);
            writers.when(() -> MeshWriter.entityFormat(any())).thenReturn(true);
            writers.when(() -> MeshWriter.push(eq(sink), any(), anyLong(), eq(4))).thenAnswer(call -> {
                writes.incrementAndGet();
                return null;
            });
            assertTrue(BloomCreatureMarkMesh.supported());
            assertFalse(BloomCreatureMarkMesh.finish());
            assertTrue(BloomCreatureMarkMesh.copyTo(output));
            assertNotNull(BloomCreatureMarkMesh.begin());
            assertNull(BloomCreatureMarkMesh.begin());
            assertFalse(BloomCreatureMarkMesh.finish());
            for (int count : new int[] {0, 3, 8, 4}) {
                var mesh = stage(count, ByteBuffer.allocateDirect(4 * EntityVertex.STRIDE));
                assertEquals(count == 4, BloomCreatureMarkMesh.finish());
                if (count == 4) {
                    assertNull(BloomCreatureMarkMesh.begin());
                    assertTrue(BloomCreatureMarkMesh.copyTo(output));
                }
                verify(mesh).close();
            }
            assertEquals(1, writes.get());
            var missing = stage(4, null);
            assertFalse(BloomCreatureMarkMesh.finish());
            verify(missing).close();
            var wrongMode = stage(4, ByteBuffer.allocateDirect(4 * EntityVertex.STRIDE));
            when(wrongMode.drawState().primitiveTopology()).thenReturn(PrimitiveTopology.TRIANGLE_FAN);
            assertFalse(BloomCreatureMarkMesh.finish());
            verify(wrongMode).close();
            var dropped = stage(4, ByteBuffer.allocateDirect(4 * EntityVertex.STRIDE));
            assertTrue(BloomCreatureMarkMesh.finish());
            BloomCreatureMarkMesh.discard();
            verify(dropped).close();
            writers.when(() -> MeshWriter.of(output)).thenReturn(null);
            var unsupported = stage(4, ByteBuffer.allocateDirect(4 * EntityVertex.STRIDE));
            assertTrue(BloomCreatureMarkMesh.finish());
            assertFalse(BloomCreatureMarkMesh.copyTo(output));
            verify(unsupported).close();
            BloomCreatureMarkMesh.abandon();
            verify(storage.constructed().getFirst()).close();
            assertEquals(1, writes.get());
            assertEquals(1, storage.constructed().size());
            assertEquals(9, builders.constructed().size());
        } finally {
            BloomCreatureMarkMesh.abandon();
        }
    }

    @Test
    void failedMeshCloseStillReleasesStorageAndAllowsANewDraw() {
        try (var storage = mockConstruction(ByteBufferBuilder.class);
             var builders = mockConstruction(BufferBuilder.class);
             var writers = mockStatic(MeshWriter.class)) {
            writers.when(() -> MeshWriter.of(any(BufferBuilder.class))).thenReturn(mock(VertexBufferWriter.class));
            writers.when(() -> MeshWriter.entityFormat(any())).thenReturn(true);
            var mesh = stage(4, ByteBuffer.allocateDirect(4 * EntityVertex.STRIDE));
            assertTrue(BloomCreatureMarkMesh.finish());
            doThrow(new IllegalStateException("close failed")).when(mesh).close();
            assertThrows(IllegalStateException.class, BloomCreatureMarkMesh::abandon);
            verify(storage.constructed().getFirst()).close();
            assertNotNull(BloomCreatureMarkMesh.begin());
            assertEquals(2, builders.constructed().size());
            assertEquals(2, storage.constructed().size());
            BloomCreatureMarkMesh.abandon();
            verify(mesh).close();
            verify(storage.constructed().getLast()).close();
        } finally {
            BloomCreatureMarkMesh.abandon();
        }
    }

    private static MeshData stage(int count, ByteBuffer data) {
        var builder = (BufferBuilder) BloomCreatureMarkMesh.begin();
        var mesh = mock(MeshData.class);
        var state = mock(MeshData.DrawState.class);
        when(state.vertexCount()).thenReturn(count);
        when(state.primitiveTopology()).thenReturn(PrimitiveTopology.QUADS);
        when(mesh.drawState()).thenReturn(state);
        when(mesh.vertexBuffer()).thenReturn(data);
        when(builder.build()).thenReturn(mesh);
        return mesh;
    }
}
