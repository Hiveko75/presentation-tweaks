package io.github.hiveko.presentationtweaks.bloom;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import java.util.List;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.mockito.ArgumentCaptor;
import org.junit.jupiter.api.Test;

class FrameBackingTest {

    @Test
    void submitsOnlyTheBackingAndStopsQueuedDrawsOnFailure() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var blocks = mock(BlockRenderDispatcher.class);
        var model = mock(BlockStateModel.class);
        var part = mock(BlockModelPart.class);
        var centre = mock(BakedQuad.class, RETURNS_DEEP_STUBS);
        var border = mock(BakedQuad.class, RETURNS_DEEP_STUBS);
        when(centre.sprite().contents().name()).thenReturn(Identifier.withDefaultNamespace("block/glow_item_frame"));
        when(blocks.getBlockModel(any())).thenReturn(model);
        when(model.collectParts(any())).thenReturn(List.of(part));
        when(part.getQuads(null)).thenReturn(List.of(border, centre));
        var queue = mock(SubmitNodeCollector.class);
        var layer = mock(OrderedSubmitNodeCollector.class);
        when(queue.order(1)).thenReturn(layer);
        var type = mock(RenderType.class);
        var pose = new PoseStack();
        var original = pose.last();
        try (var pass = mockStatic(BloomPass.class); var settings = mockStatic(BloomSettings.class);
             var items = mockStatic(BloomItemGlow.class); var dark = mockStatic(BloomDark.class);
             var marks = mockStatic(MarkTypes.class); var mobs = mockStatic(BloomCreatureGlow.class)) {
            pass.when(BloomPass::marking).thenReturn(true);
            settings.when(BloomSettings::items).thenReturn(true);
            items.when(BloomItemGlow::inWorld).thenReturn(true);
            mobs.when(() -> BloomCreatureGlow.markLight(null, 123)).thenReturn(64);
            BloomFrameGlow.submit(blocks, Direction.UP, Vec3.ZERO, 123, pose, queue);
            verifyNoInteractions(layer);
            marks.when(() -> MarkTypes.frame(false)).thenReturn(type);
            for (var face : List.of(Direction.NORTH, Direction.UP, Direction.DOWN)) {
                BloomFrameGlow.submit(blocks, face, Vec3.ZERO, 123, pose, queue);
                assertSame(original, pose.last());
            }
            var draws = ArgumentCaptor.forClass(BloomFrameGlow.class);
            verify(layer, times(3)).submitCustomGeometry(same(pose), same(type), draws.capture());
            var target = mock(VertexConsumer.class);
            var draw = draws.getValue();
            assertSame(centre, draw.face());
            assertEquals(64, draw.light());
            draw.render(pose.last(), target);
            verify(target).putBulkData(any(), same(centre), anyFloat(), anyFloat(), anyFloat(), anyFloat(),
                    eq(64), anyInt());
            items.when(BloomItemGlow::frameFailure).thenReturn(true);
            draw.render(pose.last(), target);
            verifyNoMoreInteractions(target);
        }
    }
}
