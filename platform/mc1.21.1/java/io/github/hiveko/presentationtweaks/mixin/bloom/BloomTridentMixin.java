package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.hiveko.presentationtweaks.bloom.BloomCreatureGlow;
import net.minecraft.client.model.TridentModel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.ThrownTridentRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Bloom: a thrown trident, whose buffer comes from another place than those of {@link BloomMobRendererMixin}. */
@Mixin(ThrownTridentRenderer.class)
public abstract class BloomTridentMixin {
    @ModifyArg(method = "render(Lnet/minecraft/world/entity/projectile/ThrownTrident;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", require = 0, index = 1,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/ItemRenderer;getFoilBufferDirect(Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/renderer/RenderType;ZZ)Lcom/mojang/blaze3d/vertex/VertexConsumer;"))
    private RenderType pt$asked(RenderType type) {
        return BloomCreatureGlow.asked(type);
    }

    @WrapOperation(method = "render(Lnet/minecraft/world/entity/projectile/ThrownTrident;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", require = 0,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/TridentModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;II)V"))
    private void pt$model(TridentModel model, PoseStack pose, VertexConsumer buffer, int light, int overlay,
                          Operation<Void> original) {
        original.call(model, pose, buffer, light, overlay);
        BloomCreatureGlow.mark(pose, -1, (again, mesh, sky) -> model.renderToBuffer(again, mesh, sky, overlay));
    }
}
