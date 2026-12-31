package io.github.hiveko.presentationtweaks.bloom;

import static org.mockito.Mockito.*;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.hiveko.presentationtweaks.mixin.bloom.BloomItemFeatureMixin;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.List;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.OutlineBufferSource;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Item marks are white whatever tint the item has: a resource pack's shader may read the tint as an instruction. */
class ItemMarkColourTest {
    private static final int LIGHT = 15 << 20 | 15 << 4;
    private static final int OVERLAY = 3 << 16 | 5;

    @Test
    void marksAreWhiteWithTheLightAndOverlayOfTheItem() throws Throwable {
        var face = new BakedQuad(new Vector3f(), new Vector3f(1, 0, 0), new Vector3f(1, 1, 0),
                new Vector3f(0, 1, 0), 0L, 0L, 0L, 0L, Direction.NORTH, mock(BakedQuad.MaterialInfo.class));
        var faces = List.of(face, face);
        var pose = new PoseStack().last();
        var submit = mock(SubmitNodeStorage.ItemSubmit.class);
        when(submit.quads()).thenReturn(faces);
        when(submit.pose()).thenReturn(pose);
        when(submit.lightCoords()).thenReturn(LIGHT);
        when(submit.overlayCoords()).thenReturn(OVERLAY);
        var target = mock(VertexConsumer.class);
        doCallRealMethod().when(target).putBakedQuad(any(), any(), any());
        var type = mock(RenderType.class);
        var owner = BloomItemFeatureMixin.class;
        var source = mock(MultiBufferSource.BufferSource.class);
        var marks = MethodHandles.privateLookupIn(owner, MethodHandles.lookup()).findVirtual(owner, "pt$marks",
                MethodType.methodType(void.class, MultiBufferSource.BufferSource.class, OutlineBufferSource.class,
                        SubmitNodeStorage.ItemSubmit.class, CallbackInfo.class));
        try (var glow = mockStatic(BloomItemGlow.class); var pipeline = mockStatic(BloomItemPipeline.class);
                var queue = mockStatic(MarkQueue.class)) {
            glow.when(() -> BloomItemGlow.variant(submit, faces, null)).thenReturn(0);
            pipeline.when(() -> BloomItemPipeline.type(0, 0)).thenReturn(type);
            queue.when(() -> MarkQueue.buffer(source, type)).thenReturn(target);
            marks.invoke(mock(owner), source, null, submit, null);
            glow.verify(() -> BloomItemGlow.failed(any()), never());
        }
        verify(target, times(8)).addVertex(anyFloat(), anyFloat(), anyFloat(), eq(-1), anyFloat(), anyFloat(),
                eq(OVERLAY), eq(LIGHT), anyFloat(), anyFloat(), anyFloat());
    }
}
