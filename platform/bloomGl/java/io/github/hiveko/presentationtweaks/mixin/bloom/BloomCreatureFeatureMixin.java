package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.hiveko.presentationtweaks.bloom.BloomCreatureGlow;
import io.github.hiveko.presentationtweaks.bloom.MarkQueue;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.OutlineBufferSource;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Bloom: the glowing parts of creatures. After the game has put one model into its buffers, a model with a glow
 * texture (see {@link BloomCreatureGlow}) is drawn a second time, for the mark draw of that texture. The model is
 * still posed for its state. It is drawn into a list of this mod with a pose stack of this mod, set from the
 * entry's own pose; the game's pose stack and its buffers are not used. The marks are drawn once the game has drawn
 * what it buffered ({@link MarkQueue}). A model whose texture is a piece of a larger sheet, or one drawn as a
 * breaking overlay, gets no mark. An optional hook, and the only thing this class takes from the game.
 */
@Mixin(ModelFeatureRenderer.class)
public abstract class BloomCreatureFeatureMixin {
    @Inject(method = "renderModel", at = @At("RETURN"), require = 0)
    private void pt$mark(SubmitNodeStorage.ModelSubmit<?> submit, RenderType drawn, VertexConsumer buffer,
                         OutlineBufferSource outlines, MultiBufferSource.BufferSource source, CallbackInfo ci) {
        if (!BloomCreatureGlow.on() || submit.sprite() != null || submit.crumblingOverlay() != null) return;
        try {
            RenderType type = BloomCreatureGlow.markType(drawn, submit.state());
            if (type == null) return;
            // the colour the model was handed on with: its alpha is how strongly a fading layer is drawn right now
            if (!BloomCreatureGlow.record(submit.model(), submit.pose(),
                    BloomCreatureGlow.markLight(submit.state(), submit.lightCoords()), submit.overlayCoords(), submit.tintedColor())) return;
            try {
                BloomCreatureGlow.copyTo(MarkQueue.buffer(source, type));
            } finally {
                // the recorded model is let go of also when the copy failed
                BloomCreatureGlow.discard();
            }
        } catch (RuntimeException failure) {
            BloomCreatureGlow.failed(failure);
        }
    }
}
