package io.github.hiveko.presentationtweaks.bloom;

import static org.mockito.Mockito.*;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.hiveko.presentationtweaks.mixin.bloom.BloomItemFeatureMixin;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.List;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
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
        var tinted = mock(BakedQuad.MaterialInfo.class);
        when(tinted.isTinted()).thenReturn(true);
        var face = new BakedQuad(new Vector3f(), new Vector3f(1, 0, 0), new Vector3f(1, 1, 0),
                new Vector3f(0, 1, 0), 0L, 0L, 0L, 0L, Direction.NORTH, tinted);
        var faces = List.of(face, face);
        var pose = new PoseStack().last();
        var submit = mock(ItemFeatureRenderer.Submit.class);
        when(submit.quads()).thenReturn(faces);
        when(submit.tintLayers()).thenReturn(new int[] {0xFF3366CC});
        when(submit.pose()).thenReturn(pose);
        when(submit.lightCoords()).thenReturn(LIGHT);
        when(submit.overlayCoords()).thenReturn(OVERLAY);
        var target = mock(VertexConsumer.class);
        doCallRealMethod().when(target).putBakedQuad(any(), any(), any());
        var type = mock(RenderType.class);
        var owner = BloomItemFeatureMixin.class;
        var renderer = mock(owner, call -> call.getMethod().getReturnType() == VertexConsumer.class ? target : null);
        var marks = MethodHandles.privateLookupIn(owner, MethodHandles.lookup()).findVirtual(owner, "pt$marks",
                MethodType.methodType(void.class, ItemFeatureRenderer.Submit.class, CallbackInfo.class));
        try (var glow = mockStatic(BloomItemGlow.class); var pipeline = mockStatic(BloomItemPipeline.class)) {
            glow.when(() -> BloomItemGlow.variant(submit, faces, null)).thenReturn(0);
            pipeline.when(() -> BloomItemPipeline.type(0, 0)).thenReturn(type);
            marks.invoke(renderer, submit, null);
            glow.verify(() -> BloomItemGlow.failed(any()), never());
        }
        verify(target, times(8)).addVertex(anyFloat(), anyFloat(), anyFloat(), eq(-1), anyFloat(), anyFloat(),
                eq(OVERLAY), eq(LIGHT), anyFloat(), anyFloat(), anyFloat());
    }
}
