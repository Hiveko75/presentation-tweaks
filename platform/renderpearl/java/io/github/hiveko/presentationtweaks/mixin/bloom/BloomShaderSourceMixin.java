package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import io.github.hiveko.presentationtweaks.bloom.BloomShaderGate;
import io.github.hiveko.presentationtweaks.bloom.BloomShaderSource;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ShaderManager.Configs.class)
public abstract class BloomShaderSourceMixin {
    @ModifyReturnValue(method = "getShader", at = @At("RETURN"))
    private String pt$source(String source, @Local(argsOnly = true) Identifier id, @Local(argsOnly = true) ShaderType type) {
        // the game's item shader, vertex stage only: one value behind defines that only the bloom's mark draw sets;
        // the game's particle shader, the same way (BloomParticles). Whether the code went in is kept with this set
        // of shaders (BloomShaderGate); a missing source counts as "not in".
        int stage = pt$shaderStage(id, type);
        if (stage >= 0) {
            String changed = source == null ? null : stage == BloomShaderGate.ITEM_VERTEX ? BloomShaderSource.itemVertex(source)
                    : stage == BloomShaderGate.PARTICLE_VERTEX ? BloomShaderSource.particleVertex(source)
                    : BloomShaderSource.particleFragment(source);
            // the three patches only ever add text, so "another text came back" is "the code went in"
            BloomShaderGate.result(this, stage, changed != null && !changed.equals(source));
            return changed;
        }
        if (source == null) return null;
        if (!"sodium".equals(id.getNamespace()) || !id.getPath().endsWith("block_layer_opaque")) return source;
        return type == ShaderType.VERTEX ? BloomShaderSource.vertex(source)
                : type == ShaderType.FRAGMENT ? BloomShaderSource.fragment(source) : source;
    }

    @org.spongepowered.asm.mixin.Unique
    private static int pt$shaderStage(Identifier id, ShaderType type) {
        if (!"minecraft".equals(id.getNamespace())) return -1;
        if ("core/item".equals(id.getPath()) && type == ShaderType.VERTEX) return BloomShaderGate.ITEM_VERTEX;
        if (!"core/particle".equals(id.getPath())) return -1;
        if (type == ShaderType.VERTEX) return BloomShaderGate.PARTICLE_VERTEX;
        return type == ShaderType.FRAGMENT ? BloomShaderGate.PARTICLE_FRAGMENT : -1;
    }
}
