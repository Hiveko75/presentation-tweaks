package io.github.hiveko.presentationtweaks.skyfade.mixin;

import io.github.hiveko.presentationtweaks.skyfade.CloudTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Notes that the game's clouds were drawn ({@link CloudTexture#gameDrew}). On Minecraft 1.21.1 Sodium draws them with
 * a renderer of its own, called from the game's renderClouds. The same note for the game's own drawing, which is used
 * when Sodium's is switched off, is in {@link LevelRendererMixin}.
 * Not required: without it the smooth way simply stays off.
 */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.immediate.CloudRenderer", remap = false)
public abstract class SodiumCloudRendererMixin {
    @Inject(method = "render",
            at = @At(value = "INVOKE", remap = true,
                    target = "Lcom/mojang/blaze3d/vertex/VertexBuffer;drawWithShader(Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lnet/minecraft/client/renderer/ShaderInstance;)V"),
            require = 0)
    private void skyFade$cloudsDrawn(CallbackInfo ci) {
        CloudTexture.gameDrew();
    }
}
