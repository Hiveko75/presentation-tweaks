package io.github.hiveko.presentationtweaks.skyfade.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderTarget;
import io.github.hiveko.presentationtweaks.skyfade.CloudTarget;
import net.minecraft.client.renderer.CloudRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Lets the game's cloud renderer draw into Sky Fade's cloud picture while that is being made, and notes when the game
 * draws its own clouds ({@link CloudTarget#select}). The renderer asks for the target of its own that the clouds have
 * with Improved Transparency, and draws on the main one if there is none; that question is answered here. It comes
 * right before the draw call, so a mod that stops the game's clouds earlier and draws its own leaves it unreached; Sky
 * Fade then uses the pattern instead of the cloud picture.
 * Not required: if another mod replaces this method, the smooth way simply stays off.
 */
@Mixin(CloudRenderer.class)
public abstract class CloudRendererMixin {
    @WrapOperation(method = "render",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/LevelRenderer;getCloudsTarget()Lcom/mojang/blaze3d/pipeline/RenderTarget;"),
            require = 0)
    private RenderTarget skyFade$cloudPicture(LevelRenderer renderer, Operation<RenderTarget> original) {
        return CloudTarget.INSTANCE.select(() -> original.call(renderer));
    }
}
