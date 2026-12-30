package io.github.hiveko.presentationtweaks.bloom;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.concurrent.atomic.AtomicInteger;
import net.caffeinemc.mods.sodium.api.vertex.buffer.VertexBufferWriter;
import net.caffeinemc.mods.sodium.api.vertex.format.common.EntityVertex;
import org.junit.jupiter.api.Test;
import org.lwjgl.system.MemoryStack;

/** Sodium 0.8.14 for Minecraft 1.21.1 renamed the method that takes a whole model; both names are looked for. */
class MeshWriterTest {
    @Test
    void handsAWholeModelToSodiumsWriter() {
        assertTrue(MeshWriter.FOUND);
        assertNull(MeshWriter.of(mock(VertexConsumer.class)));
        var calls = new AtomicInteger();
        var writer = mock(VertexBufferWriter.class, call -> {
            if (call.getMethod().getName().endsWith("push")) {
                assertEquals(42L, (long) call.getArgument(1));
                assertEquals(8, (int) call.getArgument(2));
                assertSame(EntityVertex.FORMAT, call.getArgument(3));
                calls.incrementAndGet();
            }
            return RETURNS_DEFAULTS.answer(call);
        });
        MeshWriter.push(writer, (MemoryStack) null, 42L, 8);
        assertEquals(1, calls.get());
    }

    @Test
    void aFailureReachesTheCallerAndAnUnknownNameIsNotFound() throws ReflectiveOperationException {
        var failure = new IllegalArgumentException("bad geometry");
        var writer = mock(VertexBufferWriter.class, call -> { throw failure; });
        assertSame(failure, assertThrows(IllegalArgumentException.class, () -> MeshWriter.push(writer, null, 0, 0)));
        var find = MeshWriter.class.getDeclaredMethod("find", boolean.class, String[].class);
        find.setAccessible(true);
        assertNull(find.invoke(null, false, new String[] {"missing"}));
        assertNull(find.invoke(null, true, new String[] {"missing"}));
    }
}
