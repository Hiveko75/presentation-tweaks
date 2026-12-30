package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.llamalad7.mixinextras.sugar.Local;
import io.github.hiveko.presentationtweaks.fxaa.BloomGame;
import net.minecraft.client.renderer.LevelRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Bloom: notes the projection the world is drawn with; the glow pass works out positions from the depth with it. */
@Mixin(LevelRenderer.class)
public abstract class BloomProjectionMixin {
    // three matrices are handed over: the view's turn, the projection, and a wider projection for culling
    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void pt$projection(CallbackInfo ci, @Local(argsOnly = true, ordinal = 1) Matrix4f projection) {
        BloomGame.worldProjection(projection);
    }
}
