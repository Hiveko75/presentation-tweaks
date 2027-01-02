package io.github.hiveko.presentationtweaks.mixin.fxaa;

import io.github.hiveko.presentationtweaks.halo.SkyHalo;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * The sun and moon halo: notes the projection the world is drawn with. It holds the sway of walking and the
 * distortion of nausea, which turn the sky too, so the halo stays on the sun. Nothing is changed.
 * The target names its argument: the same method also hands over a {@code Projection}, later in this method.
 */
@Mixin(GameRenderer.class)
public abstract class HaloProjectionMixin {
    @ModifyArg(method = "renderLevel", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/ProjectionMatrixBuffer;getBuffer(Lorg/joml/Matrix4f;)Lcom/mojang/blaze3d/buffers/GpuBufferSlice;"))
    protected Matrix4f presentationTweaks$haloProjection(Matrix4f projection) {
        SkyHalo.projection(projection);
        return projection;
    }
}
