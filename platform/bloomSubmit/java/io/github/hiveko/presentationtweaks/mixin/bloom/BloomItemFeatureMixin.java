package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.hiveko.presentationtweaks.bloom.BloomItemGlow;
import io.github.hiveko.presentationtweaks.bloom.BloomItemPipeline;
import io.github.hiveko.presentationtweaks.bloom.ItemMarkFace;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.feature.RenderTypeFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Bloom: items that are light sources. After the game has put the faces of one item draw into its buffers, the
 * faces of a listed item are put a second time, into the mark draw. That draw type is never merged into an earlier
 * draw, so the game adds it behind every draw that exists at this point, the item's own included: the mark is
 * written after the item is drawn, whatever shader and blending drew it. One mark draw per texture atlas the faces
 * use. The glint and the outline of a glowing entity are separate draws and are left alone.
 *
 * <p>The marks are always white. A resource pack's item shader may read a face's tint as an instruction, such as
 * "draw this face as a large glow". The game's own {@link QuadInstance} still holds the last tint of the item, which
 * would give that instruction to every face. Where the mark's shader needs it, the alpha is that of the face's own
 * tint ({@link ItemMarkFace}).
 */
@Mixin(ItemFeatureRenderer.class)
public abstract class BloomItemFeatureMixin extends RenderTypeFeatureRenderer<ItemFeatureRenderer.Submit> {
    @Inject(method = "prepareMainSubmit", at = @At("RETURN"))
    private void pt$marks(ItemFeatureRenderer.Submit submit, CallbackInfo ci) {
        int variant = BloomItemGlow.variant(submit, submit.quads(), submit.displayContext());
        if (variant < 0) return;
        try {
            var white = new QuadInstance();
            white.setLightCoords(submit.lightCoords());
            white.setOverlayCoords(submit.overlayCoords());
            for (int atlas = 0; atlas < BloomItemPipeline.ATLASES; atlas++) {
                VertexConsumer marks = null;
                for (BakedQuad quad : submit.quads()) {
                    if (BloomItemPipeline.atlas(quad.materialInfo().itemRenderType()) != atlas) continue;
                    if (marks == null) {
                        RenderType type = BloomItemPipeline.type(atlas, variant);
                        if (type == null) break;
                        marks = this.getVertexBuilder(ItemMarkFace.type(submit, type));
                    }
                    white.setColor(ItemMarkFace.colour(submit, quad.materialInfo()));
                    marks.putBakedQuad(submit.pose(), quad, white);
                }
            }
        } catch (RuntimeException failure) {
            BloomItemGlow.failed(failure);
        }
    }
}
