package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.hiveko.presentationtweaks.bloom.BloomFrameGlow;
import io.github.hiveko.presentationtweaks.bloom.BloomItemGlow;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.entity.ItemFrameRenderer;
import net.minecraft.client.renderer.entity.state.ItemFrameRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Bloom: the backing of a Glow Item Frame. More Culling draws the whole frame itself on this version and leaves the
 * game's method early, so the mark is handed on before anything else. It is still drawn after the frame, because it
 * is put into a later group.
 */
@Mixin(ItemFrameRenderer.class)
public abstract class BloomFrameMixin {
    @Shadow @Final private BlockRenderDispatcher blockRenderer;

    @Shadow public abstract Vec3 getRenderOffset(ItemFrameRenderState state);

    @Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/ItemFrameRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/CameraRenderState;)V",
            at = @At("HEAD"))
    private void pt$frame(ItemFrameRenderState state, PoseStack pose, SubmitNodeCollector collector,
                          CameraRenderState camera, CallbackInfo ci) {
        if (!state.isGlowFrame || state.isInvisible || state.mapId != null || BloomItemGlow.frameFailure()) return;
        try {
            BloomFrameGlow.submit(this.blockRenderer, state.direction, this.getRenderOffset(state), state.lightCoords, pose, collector);
        } catch (RuntimeException | LinkageError failure) {
            BloomItemGlow.frameFailed(failure);
        }
    }
}
