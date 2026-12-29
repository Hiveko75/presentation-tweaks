package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.hiveko.presentationtweaks.bloom.BloomCreatureGlow;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.feature.RenderTypeFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Bloom: the glowing parts of creatures. After the game has put one model into its buffers, a model with a glow
 * texture (see {@link BloomCreatureGlow}) is put a second time, into the mark draw of that texture. The pose is
 * still the model's (prepareModel sets it first) and the model is still posed for its state. The mark draw type is
 * never merged into an earlier draw, so it comes behind every draw that exists at this point, as for items. A model
 * whose texture is a piece of a larger sheet, or one drawn as a breaking overlay, gets no mark. An optional hook.
 */
@Mixin(ModelFeatureRenderer.class)
public abstract class BloomCreatureFeatureMixin extends RenderTypeFeatureRenderer<ModelFeatureRenderer.Submit<?>> {
    @Shadow @Final private PoseStack poseStack;

    @Inject(method = "prepareModel", at = @At("RETURN"), require = 0)
    private void pt$mark(ModelFeatureRenderer.Submit<?> submit, CallbackInfo ci) {
        if (!BloomCreatureGlow.on() || submit.uvMapping() != null || submit.sheetedDecalPose() != null) return;
        try {
            RenderType type = BloomCreatureGlow.markType(submit.renderType(), submit.state());
            if (type == null) return;
            VertexConsumer marks = this.getVertexBuilder(type);
            submit.model().renderToBuffer(this.poseStack, marks,
                    BloomCreatureGlow.markLight(submit.state(), submit.lightCoords()), submit.overlayCoords(), -1);
        } catch (RuntimeException failure) {
            BloomCreatureGlow.failed(failure);
        }
    }
}
