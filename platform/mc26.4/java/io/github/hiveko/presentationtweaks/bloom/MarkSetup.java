package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import io.github.hiveko.presentationtweaks.mixin.bloom.RenderTypeAccessor;
import java.util.function.Consumer;
import net.minecraft.client.renderer.rendertype.LayeringTransform;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

/** Bind the non-translucent mark to this renderer's pipeline and pass layout. */
final class MarkSetup {
    private MarkSetup() {}

    static RenderPipeline pipeline(RenderType type) {
        return ((RenderTypeAccessor) type).pt$nonOitPipeline();
    }

    // Already in a later submit group. Consecutive frame centres can share one draw.
    static RenderType frame(RenderPipeline pipeline, Identifier texture) {
        return RenderTypeAccessor.pt$create("pt_bloom_frame_mark", RenderSetup.nonOitBuilder(pipeline)
                .withTexture("Sampler0", texture).useLightmap().useOverlay()
                .setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING_FORWARD).createRenderSetup());
    }

    static RenderType create(String name, RenderPipeline pipeline, Identifier texture) {
        RenderType type = RenderTypeAccessor.pt$create(name, RenderSetup.nonOitBuilder(pipeline)
                .withTexture("Sampler0", texture).useLightmap().useOverlay().createRenderSetup());
        ((BloomMarkType) (Object) type).presentationTweaks$markOnly();
        return type;
    }

    static boolean ready(RenderPipeline pipeline, RenderPassLayout.Subpass subpass, String kind, Consumer<RuntimeException> failed) {
        try {
            if (RenderSystem.getCompiledPipelineNullable(pipeline, subpass) != null) return true;
            failed.accept(new IllegalStateException("The bloom's " + kind + " mark pipeline did not compile: " + pipeline.getLocation()));
        } catch (RuntimeException failure) {
            failed.accept(failure);
        }
        return false;
    }
}
