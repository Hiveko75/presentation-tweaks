package io.github.hiveko.presentationtweaks.bloom;

import static io.github.hiveko.presentationtweaks.StaticCalls.assertCalls;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import io.github.hiveko.presentationtweaks.mixin.bloom.BloomFrameAccess;
import io.github.hiveko.presentationtweaks.mixin.bloom.BloomFrameMixin;
import io.github.hiveko.presentationtweaks.mixin.bloom.BloomCreatureFeatureMixin;
import io.github.hiveko.presentationtweaks.mixin.bloom.BloomItemFeatureMixin;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.entity.state.ItemFrameRenderState;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.saveddata.maps.MapId;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.mockito.ArgumentCaptor;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

class FeatureTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void creatureMarksAlwaysReleaseRecordedGeometryWhenCopyFails() throws Throwable {
        var loader = mock(FabricLoader.class);
        var owner = BloomCreatureFeatureMixin.class;
        var renderer = mock(owner, RETURNS_DEEP_STUBS);
        var submit = mock(ModelFeatureRenderer.Submit.class);
        var type = mock(RenderType.class);
        var mark = MethodHandles.privateLookupIn(owner, MethodHandles.lookup()).findVirtual(owner, "pt$mark",
                MethodType.methodType(void.class, ModelFeatureRenderer.Submit.class, CallbackInfo.class));
        try (var fabric = mockStatic(FabricLoader.class)) {
            fabric.when(FabricLoader::getInstance).thenReturn(loader);
            try (var glow = mockStatic(BloomCreatureGlow.class)) {
                mark.invoke(renderer, submit, null);
                verifyNoInteractions(submit);
                glow.when(BloomCreatureGlow::on).thenReturn(true);
                mark.invoke(renderer, submit, null);
                glow.when(() -> BloomCreatureGlow.markType(null, null)).thenReturn(type);
                mark.invoke(renderer, submit, null);
                assertCalls(glow, BloomCreatureGlow::discard, never());
                glow.when(() -> BloomCreatureGlow.record(null, null, 0, 0, 0)).thenReturn(true);
                var failure = new IllegalStateException("rejected mark");
                glow.when(() -> BloomCreatureGlow.copyTo(any())).thenThrow(failure);
                mark.invoke(renderer, submit, null);
                assertCalls(glow, BloomCreatureGlow::discard);
                assertCalls(glow, () -> BloomCreatureGlow.failed(failure));
            }
        }
    }

    @Test
    void onlyVisibleGlowFramesWithoutMapsSubmitABacking() throws Throwable {
        var owner = BloomFrameMixin.class;
        var renderer = mock(owner);
        var hook = MethodHandles.privateLookupIn(owner, MethodHandles.lookup()).findVirtual(owner, "pt$frame",
                MethodType.methodType(void.class, ItemFrameRenderState.class, PoseStack.class,
                        SubmitNodeCollector.class, CameraRenderState.class, CallbackInfo.class)).bindTo(renderer);
        // No Mixins run here. A constructor-free state leaves frameModel null, so the hook can pass
        // through its accessor cast to the mocked submit without needing a transformed game class.
        var state = mock(ItemFrameRenderState.class);
        var pose = new PoseStack();
        var collector = mock(SubmitNodeCollector.class);
        state.lightCoords = 5 << 20;
        try (var frames = mockStatic(BloomFrameGlow.class)) {
            hook.invoke(state, pose, collector, null, null);
            state.isGlowFrame = true;
            state.isInvisible = true;
            hook.invoke(state, pose, collector, null, null);
            state.isInvisible = false;
            state.mapId = new MapId(1);
            hook.invoke(state, pose, collector, null, null);
            frames.verifyNoInteractions();

            state.mapId = null;
            hook.invoke(state, pose, collector, null, null);
            assertCalls(frames, () -> BloomFrameGlow.submit(null, state.lightCoords, pose, collector));
        }
    }

    @Test
    void frameMarksOnlyTheBackingWithTheOriginalSkyLightAndPose() {
        var loader = mock(FabricLoader.class);
        var frame = mock(BloomFrameAccess.class);
        var part = mock(BlockStateModelPart.class);
        var wood = mock(BakedQuad.class, RETURNS_DEEP_STUBS);
        var centre = mock(BakedQuad.class, RETURNS_DEEP_STUBS);
        when(wood.materialInfo().sprite().contents().name()).thenReturn(Identifier.withDefaultNamespace("block/birch_planks"));
        when(centre.materialInfo().sprite().contents().name()).thenReturn(Identifier.withDefaultNamespace("block/glow_item_frame"));
        when(part.getQuads(null)).thenReturn(List.of(wood, centre, wood));
        when(frame.pt$parts()).thenReturn(List.of(part));
        var transform = new Matrix4f().translation(0, 0, 1);
        when(frame.pt$transform()).thenReturn(transform);
        var pose = mock(PoseStack.class);
        var collector = mock(SubmitNodeCollector.class);
        var later = mock(OrderedSubmitNodeCollector.class);
        when(collector.order(1)).thenReturn(later);
        var type = mock(RenderType.class);
        int light = 5 << 20;
        try (var fabric = mockStatic(FabricLoader.class)) {
            fabric.when(FabricLoader::getInstance).thenReturn(loader);
            try (var settings = mockStatic(BloomSettings.class);
                 var pass = mockStatic(BloomPass.class); var dark = mockStatic(BloomDark.class);
                 var glow = mockStatic(BloomItemGlow.class); var types = mockStatic(MarkTypes.class)) {
                glow.when(BloomItemGlow::inWorld).thenReturn(true);
                pass.when(BloomPass::marking).thenReturn(true);
                BloomFrameGlow.submit(frame, light, pose, collector);
                types.verifyNoInteractions();
                settings.when(BloomSettings::items).thenReturn(true);
                dark.when(BloomDark::test).thenReturn(true);
                types.when(() -> MarkTypes.frame(true)).thenReturn(type);
                BloomFrameGlow.submit(frame, light | 0xF0, pose, collector);
            }
        }
        var mark = new BloomFrameGlow(centre, light);
        verify(later).submitCustomGeometry(pose, type, mark);
        verifyNoMoreInteractions(later);
        var order = inOrder(pose);
        order.verify(pose).pushPose();
        order.verify(pose).mulPose(transform);
        order.verify(pose).popPose();
        var target = mock(VertexConsumer.class);
        var instance = ArgumentCaptor.forClass(QuadInstance.class);
        mark.render(null, target);
        verify(target).putBakedQuad(isNull(), eq(centre), instance.capture());
        assertEquals(light, instance.getValue().getLightCoords(0));

        var failure = new IllegalStateException("rejected quad");
        doThrow(failure).when(target).putBakedQuad(isNull(), eq(centre), any());
        try (var glow = mockStatic(BloomItemGlow.class)) {
            mark.render(null, target);
            assertCalls(glow, () -> BloomItemGlow.failed(failure));
        }
    }

    @Test
    void queuedFrameStopsAfterPartialWriteAndResumesOnReload() {
        var face = new BakedQuad(new Vector3f(), new Vector3f(1, 0, 0), new Vector3f(1, 1, 0),
                new Vector3f(0, 1, 0), 0L, 0L, 0L, 0L, Direction.SOUTH, mock(BakedQuad.MaterialInfo.class));
        var first = new BloomFrameGlow(face, 0);
        var queued = new BloomFrameGlow(face, 5 << 20);
        var pose = new PoseStack().last();
        var target = mock(VertexConsumer.class);
        doCallRealMethod().when(target).putBakedQuad(eq(pose), eq(face), any());
        // Let Minecraft emit one vertex before the consumer fails on the second.
        doNothing().doThrow(new IllegalStateException("partial quad")).when(target).addVertex(
                anyFloat(), anyFloat(), anyFloat(), anyInt(), anyFloat(), anyFloat(),
                anyInt(), anyInt(), anyFloat(), anyFloat(), anyFloat());
        try {
            first.render(pose, target);
            assertTrue(BloomItemGlow.failure());
            verify(target, times(2)).addVertex(anyFloat(), anyFloat(), anyFloat(), anyInt(), anyFloat(),
                    anyFloat(), anyInt(), anyInt(), anyFloat(), anyFloat(), anyFloat());
            clearInvocations(target);
            queued.render(pose, target);
            verifyNoInteractions(target);
        } finally {
            BloomItemGlow.reloaded();
        }
        var fresh = mock(VertexConsumer.class);
        new BloomFrameGlow(face, 0).render(pose, fresh);
        verify(fresh).putBakedQuad(eq(pose), eq(face), any());
    }

    @Test
    void itemsUseOnlyMatchingAtlasQuadsAndStopOnFailure() throws Throwable {
        var owner = BloomItemFeatureMixin.class;
        var renderer = mock(owner, RETURNS_DEEP_STUBS);
        var submit = mock(ItemFeatureRenderer.Submit.class);
        var type = mock(RenderType.class);
        var face = mock(BakedQuad.class, RETURNS_DEEP_STUBS);
        var material = face.materialInfo().itemRenderType();
        var faces = List.of(face, face);
        when(submit.quads()).thenReturn(faces);
        var mark = MethodHandles.privateLookupIn(owner, MethodHandles.lookup()).findVirtual(owner, "pt$marks",
                MethodType.methodType(void.class, ItemFeatureRenderer.Submit.class, CallbackInfo.class));
        try (var glow = mockStatic(BloomItemGlow.class); var pipeline = mockStatic(BloomItemPipeline.class)) {
            glow.when(() -> BloomItemGlow.variant(submit, faces, null)).thenReturn(-1, 1);
            mark.invoke(renderer, submit, null);
            pipeline.verifyNoInteractions();
            pipeline.when(() -> BloomItemPipeline.atlas(material)).thenReturn(1);
            mark.invoke(renderer, submit, null);
            pipeline.when(() -> BloomItemPipeline.type(1, 1)).thenReturn(type);
            mark.invoke(renderer, submit, null);
            assertCalls(pipeline, () -> BloomItemPipeline.type(1, 1), times(2));
            assertCalls(pipeline, () -> BloomItemPipeline.type(0, 1), never());
            var failure = new IllegalStateException("rejected atlas");
            pipeline.when(() -> BloomItemPipeline.atlas(material)).thenThrow(failure);
            mark.invoke(renderer, submit, null);
            assertCalls(glow, () -> BloomItemGlow.failed(failure));
        }
    }
}
