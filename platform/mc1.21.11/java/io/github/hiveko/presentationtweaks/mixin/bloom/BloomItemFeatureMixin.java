package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.hiveko.presentationtweaks.bloom.BloomItemGlow;
import io.github.hiveko.presentationtweaks.bloom.BloomItemPipeline;
import io.github.hiveko.presentationtweaks.bloom.MarkQueue;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.OutlineBufferSource;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Bloom: items that are light sources. After the game has put the faces of one item draw into its buffers, the
 * faces of a listed item are put a second time, into the mark draw, which is drawn once the game has drawn the item
 * ({@link MarkQueue}), whatever shader and blending drew it. On this version all faces of one draw share a draw type,
 * and with it the texture atlas. The glint and the outline of a glowing entity are separate draws and are left alone.
 */
@Mixin(ItemFeatureRenderer.class)
public abstract class BloomItemFeatureMixin {
    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;popPose()V"))
    private void pt$marks(SubmitNodeCollection collection, MultiBufferSource.BufferSource source, OutlineBufferSource outlines,
                          CallbackInfo ci, @Local SubmitNodeStorage.ItemSubmit submit) {
        int variant = BloomItemGlow.variant(submit, submit.quads(), submit.displayContext());
        if (variant < 0) return;
        int atlas = BloomItemPipeline.atlas(submit.renderType());
        if (atlas < 0) return;
        try {
            RenderType type = BloomItemPipeline.type(atlas, variant);
            if (type == null) return;
            VertexConsumer marks = MarkQueue.buffer(source, type);
            // the mark reads the texture's own colour, so a tint does not matter
            for (BakedQuad quad : submit.quads())
                marks.putBulkData(submit.pose(), quad, 1f, 1f, 1f, 1f, submit.lightCoords(), submit.overlayCoords());
        } catch (RuntimeException failure) {
            MarkQueue.clear();
            BloomItemGlow.failed(failure);
        }
    }
}
