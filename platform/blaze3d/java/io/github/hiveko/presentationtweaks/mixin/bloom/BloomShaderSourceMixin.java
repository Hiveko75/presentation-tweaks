package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.shaders.ShaderType;
import io.github.hiveko.presentationtweaks.bloom.BloomShaderGate;
import io.github.hiveko.presentationtweaks.bloom.BloomShaderSource;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Bloom: adds the bloom's code to a shader's text where the game's shader cache hands it out for compiling, both for
 * the pipelines it compiles at a reload and for those made later. The code sits behind defines that only the bloom's
 * own pipelines set. Sky Fade's change to Sodium's terrain shader comes after this one.
 */
@Mixin(targets = "net.minecraft.client.renderer.ShaderManager$CompilationCache")
public abstract class BloomShaderSourceMixin {
    @ModifyReturnValue(method = "getShaderSource", at = @At("RETURN"))
    private String pt$source(String source, @Local(argsOnly = true) Identifier id, @Local(argsOnly = true) ShaderType type) {
        String changed = BloomShaderSource.patch(source, id, type);
        int stage = BloomShaderSource.stage(id, type);
        // the patches only ever add text, so "another text came back" is "the code went in"; a missing source is "not in"
        if (stage >= 0) BloomShaderGate.result(this, stage, changed != null && !changed.equals(source));
        return changed;
    }
}
