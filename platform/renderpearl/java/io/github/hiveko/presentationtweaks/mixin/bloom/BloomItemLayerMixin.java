package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import io.github.hiveko.presentationtweaks.bloom.BloomItemGlow;
import io.github.hiveko.presentationtweaks.bloom.BloomItemLayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/**
 * Bloom: an item layer keeps the rule of its item stack and has it in scope while it hands its faces on
 * ({@link BloomItemGlow}). The faces themselves are not looked at: another mod may hand on a changed copy of the
 * lists (More Culling leaves out the faces of a framed item that cannot be seen).
 */
@Mixin(ItemStackRenderState.LayerRenderState.class)
public abstract class BloomItemLayerMixin implements BloomItemLayer {
    @Unique private byte pt$rule = BloomItemGlow.NONE;

    @Override
    public void presentationTweaks$rule(byte rule) { this.pt$rule = rule; }

    @WrapMethod(method = "submit")
    private void pt$scope(PoseStack pose, SubmitNodeCollector collector, int light, int overlay, int outline,
                          Operation<Void> original) {
        byte before = BloomItemGlow.submitting(this.pt$rule);
        try {
            original.call(pose, collector, light, overlay, outline);
        } finally {
            BloomItemGlow.submitted(before);
        }
    }
}
