package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.hiveko.presentationtweaks.bloom.BloomItemGlow;
import io.github.hiveko.presentationtweaks.bloom.BloomItemPipeline;
import io.github.hiveko.presentationtweaks.bloom.MarkQueue;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.OutlineBufferSource;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Bloom: items that are light sources. After the game has put the faces of one item draw into its buffers, the
 * faces of a listed item are put a second time, into the mark draw, which is drawn once the game has drawn the item
 * ({@link MarkQueue}), whatever shader and blending drew it. One mark draw per texture atlas the faces use. The
 * glint and the outline of a glowing entity are separate draws and are left alone.
 */
@Mixin(ItemFeatureRenderer.class)
public abstract class BloomItemFeatureMixin {
    @Shadow @Final private QuadInstance quadInstance;

    @Inject(method = "renderItem", at = @At("RETURN"))
    private void pt$marks(MultiBufferSource.BufferSource source, OutlineBufferSource outlines,
                          SubmitNodeStorage.ItemSubmit submit, CallbackInfo ci) {
        int variant = BloomItemGlow.variant(submit, submit.quads(), submit.displayContext());
        if (variant < 0) return;
        try {
            for (int atlas = 0; atlas < BloomItemPipeline.ATLASES; atlas++) {
                VertexConsumer marks = null;
                for (BakedQuad quad : submit.quads()) {
                    if (BloomItemPipeline.atlas(quad.materialInfo().itemRenderType()) != atlas) continue;
                    if (marks == null) {
                        RenderType type = BloomItemPipeline.type(atlas, variant);
                        if (type == null) break;
                        marks = MarkQueue.buffer(source, type);
                    }
                    marks.putBakedQuad(submit.pose(), quad, this.quadInstance);
                }
            }
        } catch (RuntimeException failure) {
            MarkQueue.clear();
            BloomItemGlow.failed(failure);
        }
    }
}
