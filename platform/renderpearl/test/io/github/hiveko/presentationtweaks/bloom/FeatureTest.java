package io.github.hiveko.presentationtweaks.bloom;

import static io.github.hiveko.presentationtweaks.StaticCalls.assertCalls;
import static org.mockito.Mockito.*;

import io.github.hiveko.presentationtweaks.mixin.bloom.BloomCreatureFeatureMixin;
import io.github.hiveko.presentationtweaks.mixin.bloom.BloomItemFeatureMixin;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.server.Bootstrap;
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
