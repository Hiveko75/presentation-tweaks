package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.hiveko.presentationtweaks.bloom.BloomItemGlow;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Bloom: an item that is a light source ({@link BloomItemGlow}). Its mark waits until the item has been drawn. */
@Mixin(ItemRenderer.class)
public abstract class BloomItemMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void pt$mark(ItemStack stack, ItemDisplayContext context, boolean leftHand, PoseStack pose,
                         MultiBufferSource source, int light, int overlay, BakedModel model, CallbackInfo ci) {
        BloomItemGlow.mark(stack, context, leftHand, pose, light, overlay, model);
    }
}
