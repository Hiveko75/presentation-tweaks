package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.github.hiveko.presentationtweaks.bloom.BloomTerrainGl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Bloom: adds the bloom's code to Sodium's terrain shader as Sodium reads it ({@link BloomTerrainGl}). It fits before
 * Sky Fade's change to the same shader and after it.
 */
@Mixin(targets = "net.caffeinemc.mods.sodium.client.gl.shader.ShaderLoader", remap = false)
public abstract class BloomTerrainTextMixin {
    @ModifyReturnValue(method = "getShaderSource", at = @At("RETURN"))
    private static String pt$bloom(String source) {
        return BloomTerrainGl.patch(source);
    }
}
