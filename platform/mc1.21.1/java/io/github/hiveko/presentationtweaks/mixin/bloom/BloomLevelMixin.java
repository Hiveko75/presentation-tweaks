package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.MeshData;
import io.github.hiveko.presentationtweaks.bloom.BloomSky;
import io.github.hiveko.presentationtweaks.bloom.CelestialMark;
import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Bloom: the sun and the moon, and the projection the world is drawn with. The game binds the texture of each of the
 * two and then draws it, so the texture tells which one the next draw is.
 */
@Mixin(LevelRenderer.class)
public abstract class BloomLevelMixin {
    @Shadow @Final private static ResourceLocation SUN_LOCATION;
    @Shadow @Final private static ResourceLocation MOON_LOCATION;

    // two matrices are handed over: the view's turn and the projection
    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void pt$projection(CallbackInfo ci, @Local(argsOnly = true, ordinal = 1) Matrix4f projection) {
        BloomPass.worldProjection(projection);
    }

    @ModifyArg(method = "renderSky", index = 1, at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/systems/RenderSystem;setShaderTexture(ILnet/minecraft/resources/ResourceLocation;)V"))
    private ResourceLocation pt$body(ResourceLocation texture) {
        (SUN_LOCATION.equals(texture) ? CelestialMark.SUN : MOON_LOCATION.equals(texture) ? CelestialMark.MOON
                : CelestialMark.NONE).start();
        return texture;
    }

    @WrapOperation(method = "renderSky", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/vertex/BufferUploader;drawWithShader(Lcom/mojang/blaze3d/vertex/MeshData;)V"))
    private void pt$sky(MeshData mesh, Operation<Void> original) {
        ShaderInstance shader = BloomSky.shader(CelestialMark.take());
        if (shader == null) {
            original.call(mesh);
            return;
        }
        RenderSystem.setShader(() -> shader);
        try {
            original.call(mesh);
        } finally {
            RenderSystem.setShader(GameRenderer::getPositionTexShader);
        }
    }
}
