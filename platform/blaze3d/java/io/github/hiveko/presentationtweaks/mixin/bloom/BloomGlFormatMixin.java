package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.blaze3d.opengl.GlConst;
import io.github.hiveko.presentationtweaks.bloom.GlPrecision;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Bloom: the glow's own small pictures are half-float with OpenGL too, where the game has no name for that format
 * ({@link GlPrecision}). Every other picture gets the format the game, or cbbg, gives it.
 */
@Mixin(GlConst.class)
public abstract class BloomGlFormatMixin {
    @ModifyReturnValue(method = "toGlInternalId", at = @At("RETURN"))
    private static int pt$halfFloat(int original) {
        return GlPrecision.internalFormat(original);
    }
}
