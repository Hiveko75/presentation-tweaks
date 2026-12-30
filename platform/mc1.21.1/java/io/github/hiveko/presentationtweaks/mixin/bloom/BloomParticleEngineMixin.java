package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.google.common.collect.ImmutableList;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.Tesselator;
import io.github.hiveko.presentationtweaks.bloom.BloomParticles;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.texture.TextureManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Bloom: the game's particle loop. It gets one more kind to draw, and the marking shader right after a kind has been
 * set up ({@link BloomParticles}). AsyncParticles has a loop of its own in the same method, with the same calls.
 */
@Mixin(ParticleEngine.class)
public abstract class BloomParticleEngineMixin {
    @ModifyExpressionValue(method = "<clinit>", at = @At(value = "INVOKE", remap = false,
            target = "Lcom/google/common/collect/ImmutableList;of(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Lcom/google/common/collect/ImmutableList;"))
    private static ImmutableList<ParticleRenderType> pt$order(ImmutableList<ParticleRenderType> order) {
        return ImmutableList.copyOf(BloomParticles.withGlow(order));
    }

    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/particle/ParticleRenderType;begin(Lcom/mojang/blaze3d/vertex/Tesselator;Lnet/minecraft/client/renderer/texture/TextureManager;)Lcom/mojang/blaze3d/vertex/BufferBuilder;"))
    private BufferBuilder pt$shader(ParticleRenderType type, Tesselator tesselator, TextureManager textures,
                                    Operation<BufferBuilder> original) {
        BloomParticles.drawn();
        BufferBuilder buffer = original.call(type, tesselator, textures);
        BloomParticles.begun(type);
        return buffer;
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void pt$drawn(CallbackInfo ci) {
        BloomParticles.drawn();
    }
}
