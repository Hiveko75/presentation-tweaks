package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import io.github.hiveko.presentationtweaks.bloom.BloomShaderSource;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ShaderManager.Configs.class)
public abstract class BloomShaderSourceMixin {
    @ModifyReturnValue(method = "getShader", at = @At("RETURN"))
    private String pt$source(String source, @Local(argsOnly = true) Identifier id, @Local(argsOnly = true) ShaderType type) {
        if (source == null || !"sodium".equals(id.getNamespace()) || !id.getPath().endsWith("block_layer_opaque")) return source;
        return type == ShaderType.VERTEX ? BloomShaderSource.vertex(source)
                : type == ShaderType.FRAGMENT ? BloomShaderSource.fragment(source) : source;
    }
}
