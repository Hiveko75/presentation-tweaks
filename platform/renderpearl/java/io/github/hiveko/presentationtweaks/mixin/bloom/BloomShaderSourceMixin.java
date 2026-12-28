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
        if (source == null) return null;
        // the game's item shader: code behind defines that only the bloom's item pipeline sets (BloomItemGlow)
        if ("minecraft".equals(id.getNamespace()) && id.getPath().equals("core/item")) {
            return type == ShaderType.VERTEX ? BloomShaderSource.itemVertex(source)
                    : type == ShaderType.FRAGMENT ? BloomShaderSource.itemFragment(source) : source;
        }
        // the game's particle shader, the same way (BloomParticles)
        if ("minecraft".equals(id.getNamespace()) && id.getPath().equals("core/particle")) {
            return type == ShaderType.VERTEX ? BloomShaderSource.particleVertex(source)
                    : type == ShaderType.FRAGMENT ? BloomShaderSource.particleFragment(source) : source;
        }
        if (!"sodium".equals(id.getNamespace()) || !id.getPath().endsWith("block_layer_opaque")) return source;
        return type == ShaderType.VERTEX ? BloomShaderSource.vertex(source)
                : type == ShaderType.FRAGMENT ? BloomShaderSource.fragment(source) : source;
    }
}
