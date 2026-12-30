package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.hiveko.presentationtweaks.bloom.BloomCreatureGlow;
import net.minecraft.client.model.ParrotModel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.layers.ParrotOnShoulderLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Bloom: a parrot on a shoulder, which has a drawing method of its own. As {@link BloomMobLayerMixin}. */
@Mixin(ParrotOnShoulderLayer.class)
public abstract class BloomParrotMixin {
    @ModifyArg(method = {"method_17958", "lambda$render$1"}, require = 0,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/MultiBufferSource;getBuffer(Lnet/minecraft/client/renderer/RenderType;)Lcom/mojang/blaze3d/vertex/VertexConsumer;"))
    private RenderType pt$asked(RenderType type) {
        return BloomCreatureGlow.asked(type);
    }

    @WrapOperation(method = {"method_17958", "lambda$render$1"}, require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/model/ParrotModel;renderOnShoulder(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;IIFFFFI)V"))
    private void pt$parrot(ParrotModel model, PoseStack pose, VertexConsumer buffer, int light, int overlay, float limb,
                           float swing, float yaw, float pitch, int age, Operation<Void> original) {
        original.call(model, pose, buffer, light, overlay, limb, swing, yaw, pitch, age);
        BloomCreatureGlow.mark(pose, -1, (again, mesh, sky) ->
                model.renderOnShoulder(again, mesh, sky, overlay, limb, swing, yaw, pitch, age));
    }
}
