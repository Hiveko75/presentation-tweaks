package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import io.github.hiveko.presentationtweaks.bloom.BloomItemGlow;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Bloom: items that are light sources. The game asks each face of an item for its draw type here, for every item
 * it draws; a face with a listed texture gets the marking copy. Only the ordinary draw: the enchantment glint and
 * the outline of a glowing entity ask elsewhere and are left alone.
 */
@Mixin(ItemFeatureRenderer.class)
public abstract class BloomItemFeatureMixin {
    @WrapOperation(method = "prepareMainSubmit", require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/resources/model/geometry/BakedQuad$MaterialInfo;itemRenderType()Lnet/minecraft/client/renderer/rendertype/RenderType;"))
    private RenderType pt$glow(BakedQuad.MaterialInfo info, Operation<RenderType> original,
                               @Local(argsOnly = true) ItemFeatureRenderer.Submit submit) {
        RenderType base = original.call(info);
        return BloomItemGlow.select(base, info.sprite(), submit.displayContext());
    }
}
