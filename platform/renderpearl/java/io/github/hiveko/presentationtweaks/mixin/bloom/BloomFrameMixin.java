package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.hiveko.presentationtweaks.bloom.BloomFrameGlow;
import io.github.hiveko.presentationtweaks.bloom.BloomItemGlow;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.ItemFrameRenderer;
import net.minecraft.client.renderer.entity.state.ItemFrameRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemFrameRenderer.class)
public abstract class BloomFrameMixin {
    // The first pop restores the pose after the visible frame. More Culling can replace the submit itself.
    @Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/ItemFrameRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;popPose()V", ordinal = 0))
    private void pt$frame(ItemFrameRenderState state, PoseStack pose, SubmitNodeCollector collector,
                          CameraRenderState camera, CallbackInfo ci) {
        if (!state.isGlowFrame || state.isInvisible || state.mapId != null || BloomItemGlow.frameFailure()) return;
        try {
            BloomFrameGlow.submit((BloomFrameAccess) state.frameModel, state.lightCoords, pose, collector);
        } catch (RuntimeException | LinkageError failure) {
            // An optional accessor can fail to link on first use after a renderer update.
            BloomItemGlow.frameFailed(failure);
        }
    }
}
