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
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Bloom: items that are light sources. After the game has put the faces of one item draw into its buffers, the
 * faces of a listed item are put a second time, into the mark draw, which is drawn once the game has drawn the item
 * ({@link MarkQueue}), whatever shader and blending drew it. One mark draw per texture atlas the faces use. The
 * glint and the outline of a glowing entity are separate draws and are left alone.
 *
 * <p>The marks are always white. A resource pack's item shader may read a face's tint as an instruction, such as
 * "draw this face as a large glow". The game's own {@link QuadInstance} still holds the last tint of the item, which
 * would give that instruction to every face.
 */
@Mixin(ItemFeatureRenderer.class)
public abstract class BloomItemFeatureMixin {
    @Inject(method = "renderItem", at = @At("RETURN"))
    private void pt$marks(MultiBufferSource.BufferSource source, OutlineBufferSource outlines,
                          SubmitNodeStorage.ItemSubmit submit, CallbackInfo ci) {
        int variant = BloomItemGlow.variant(submit, submit.quads(), submit.displayContext());
        if (variant < 0) return;
        try {
            var white = new QuadInstance();
            white.setColor(-1);
            white.setLightCoords(submit.lightCoords());
            white.setOverlayCoords(submit.overlayCoords());
            for (int atlas = 0; atlas < BloomItemPipeline.ATLASES; atlas++) {
                VertexConsumer marks = null;
                for (BakedQuad quad : submit.quads()) {
                    if (BloomItemPipeline.atlas(quad.materialInfo().itemRenderType()) != atlas) continue;
                    if (marks == null) {
                        RenderType type = BloomItemPipeline.type(atlas, variant);
                        if (type == null) break;
                        marks = MarkQueue.buffer(source, type);
                    }
                    marks.putBakedQuad(submit.pose(), quad, white);
                }
            }
        } catch (RuntimeException failure) {
            MarkQueue.clear();
            BloomItemGlow.failed(failure);
        }
    }
}
