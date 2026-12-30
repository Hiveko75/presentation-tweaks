package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.hiveko.presentationtweaks.bloom.BloomCreatureGlow;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Bloom: worn armour, not its trim (a piece of a larger sheet) and not the enchantment's shine. As {@link BloomMobLayerMixin}. */
@Mixin(HumanoidArmorLayer.class)
public abstract class BloomArmorMixin {
    @ModifyArg(method = "renderModel", require = 0,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/MultiBufferSource;getBuffer(Lnet/minecraft/client/renderer/RenderType;)Lcom/mojang/blaze3d/vertex/VertexConsumer;"))
    private RenderType pt$asked(RenderType type) {
        return BloomCreatureGlow.asked(type);
    }

    @WrapOperation(method = "renderModel", require = 0, at = {
            @At(value = "INVOKE", target = "Lnet/minecraft/client/model/HumanoidModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V")})
    private void pt$coloured(@Coerce Model model, PoseStack pose, VertexConsumer buffer, int light, int overlay,
                             int colour, Operation<Void> original) {
        original.call(model, pose, buffer, light, overlay, colour);
        BloomCreatureGlow.mark(pose, colour, (again, mesh, sky) -> model.renderToBuffer(again, mesh, sky, overlay, colour));
    }
}
