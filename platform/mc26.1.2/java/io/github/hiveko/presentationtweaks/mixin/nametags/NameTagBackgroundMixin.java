package io.github.hiveko.presentationtweaks.mixin.nametags;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.hiveko.presentationtweaks.Tweaks;
import net.minecraft.client.renderer.state.OptionsRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Clean name tags (26.1.2): the name tag's dark background gets no opacity, so only the text is drawn. Only the name
 * tag's call is changed; chat and text displays keep the player's text background setting.
 */
@Mixin(targets = "net.minecraft.client.renderer.feature.NameTagFeatureRenderer$Storage")
public abstract class NameTagBackgroundMixin {
    @WrapOperation(method = "add", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/state/OptionsRenderState;getBackgroundOpacity(F)F"))
    private float presentationTweaks$noBackground(OptionsRenderState options, float fallback, Operation<Float> original) {
        return Tweaks.cleanNameTags() ? 0F : original.call(options, fallback);
    }
}
