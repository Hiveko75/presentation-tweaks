package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.hiveko.presentationtweaks.bloom.BloomFrameGlow;
import io.github.hiveko.presentationtweaks.bloom.BloomItemGlow;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.entity.ItemFrameRenderer;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Bloom: the backing of a Glow Item Frame. More Culling draws the whole frame itself on this version and leaves the
 * game's method early, so the mark is handed on before anything else. It still is drawn after the frame.
 */
@Mixin(ItemFrameRenderer.class)
public abstract class BloomFrameMixin<T extends ItemFrame> {
    @Shadow @Final private BlockRenderDispatcher blockRenderer;

    @Shadow public abstract Vec3 getRenderOffset(T frame, float tick);

    @Inject(method = "render(Lnet/minecraft/world/entity/decoration/ItemFrame;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"))
    private void pt$frame(T frame, float yaw, float tick, PoseStack pose, MultiBufferSource source, int light, CallbackInfo ci) {
        if (BloomItemGlow.frameFailure()) return;
        try {
            BloomFrameGlow.mark(this.blockRenderer, frame, this.getRenderOffset(frame, tick), light, pose);
        } catch (RuntimeException | LinkageError failure) {
            BloomItemGlow.frameFailed(failure);
        }
    }
}
