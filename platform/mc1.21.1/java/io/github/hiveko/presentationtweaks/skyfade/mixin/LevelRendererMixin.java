package io.github.hiveko.presentationtweaks.skyfade.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.vertex.PoseStack;
import io.github.hiveko.presentationtweaks.skyfade.CloudTexture;
import io.github.hiveko.presentationtweaks.skyfade.SkyExtras;
import io.github.hiveko.presentationtweaks.skyfade.SkyFade;
import io.github.hiveko.presentationtweaks.skyfade.SkyGl;
import net.minecraft.client.Camera;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Right after the sky is drawn and before the terrain: the main framebuffer holds the finished sky
 * (with everything other mods drew into it) and nothing else, and its colour is copied.
 *
 * <p>For the smooth way of showing clouds through the fade, the clouds are also drawn into a picture of their own
 * ({@link CloudTexture}), once the fog for the terrain is set: the game draws its clouds later with that same fog.
 * Just before that, the fog for Distant Horizons is worked out ({@link SkyExtras#terrainFog}).
 */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
    /** What the clouds are drawn on with the graphics setting Fabulous; null without it. */
    @Shadow
    private RenderTarget cloudsTarget;

    @Shadow
    public abstract void renderClouds(PoseStack poseStack, Matrix4f frustumMatrix, Matrix4f projectionMatrix,
                                      float partialTick, double camX, double camY, double camZ);

    @Inject(method = "renderLevel",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/LevelRenderer;renderSky(Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;FLnet/minecraft/client/Camera;ZLjava/lang/Runnable;)V",
                    shift = At.Shift.AFTER))
    private void skyFade$copySky(CallbackInfo ci) {
        CloudTexture.newFrame();
        if (!SkyFade.active()) return;
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        SkyGl.copyFromFramebuffer(main.frameBufferId, main.width, main.height);
    }

    @Inject(method = "renderLevel", require = 0,
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/FogRenderer;setupFog(Lnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/FogRenderer$FogMode;FZF)V",
                    shift = At.Shift.AFTER))
    private void skyFade$terrainFogSet(DeltaTracker deltaTracker, boolean renderBlockOutline, Camera camera, GameRenderer gameRenderer,
                                    LightTexture lightTexture, Matrix4f frustumMatrix, Matrix4f projectionMatrix, CallbackInfo ci) {
        SkyExtras.terrainFog();
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.options.getCloudsType() == CloudStatus.OFF) return;
        CloudTexture.draw(minecraft.getMainRenderTarget(), picture -> {
            RenderTarget games = this.cloudsTarget;
            if (games != null) this.cloudsTarget = picture;
            try {
                Vec3 position = camera.getPosition();
                this.renderClouds(new PoseStack(), frustumMatrix, projectionMatrix,
                        deltaTracker.getGameTimeDeltaPartialTick(false), position.x, position.y, position.z);
            } finally {
                this.cloudsTarget = games;
            }
        });
    }

    /** The game's own cloud drawing; Sodium's is noted in {@link SodiumCloudRendererMixin}. */
    @Inject(method = "renderClouds", require = 0,
            at = @At(value = "INVOKE",
                    target = "Lcom/mojang/blaze3d/vertex/VertexBuffer;drawWithShader(Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lnet/minecraft/client/renderer/ShaderInstance;)V"))
    private void skyFade$cloudsDrawn(CallbackInfo ci) {
        CloudTexture.gameDrew();
    }
}
