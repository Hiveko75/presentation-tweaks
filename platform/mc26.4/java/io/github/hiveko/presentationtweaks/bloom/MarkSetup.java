package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import io.github.hiveko.presentationtweaks.mixin.bloom.RenderTypeAccessor;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.rendertype.LayeringTransform;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

/**
 * Binds the mark to this renderer's pipeline and pass layout. The draw type names no pipeline for the stages of
 * Improved Transparency: such a draw waits for the last step ({@link SeeThroughMarks}).
 */
final class MarkSetup {
    private MarkSetup() {}

    static RenderPipeline pipeline(RenderType type) {
        return ((RenderTypeAccessor) type).pt$nonOitPipeline();
    }

    // Already in a later submit group. Consecutive frame centres can share one draw.
    static RenderType frame(RenderPipeline pipeline, Identifier texture) {
        return RenderTypeAccessor.pt$create("pt_bloom_frame_mark", RenderSetup.builder(new SeeThroughMarks.Provider(pipeline))
                .withTexture("Sampler0", texture).useLightmap().useOverlay()
                .setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING_FORWARD).createRenderSetup());
    }

    static RenderType create(String name, RenderPipeline pipeline, Identifier texture) {
        RenderType type = RenderTypeAccessor.pt$create(name, RenderSetup.builder(new SeeThroughMarks.Provider(pipeline))
                .withTexture("Sampler0", texture).useLightmap().useOverlay().createRenderSetup());
        ((BloomMarkType) (Object) type).presentationTweaks$markOnly();
        return type;
    }

    /** The bindings of a mark pipeline in the last step of Improved Transparency: its own and that step's pictures. */
    static List<BindGroupLayout> bindings(RenderPipeline base) {
        var bindings = new ArrayList<>(base.getBindGroupLayouts());
        bindings.add(BindGroupLayouts.OIT_COEFFS_DEPTH_BOUNDS_SAMPLER);
        return bindings;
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
