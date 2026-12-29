package io.github.hiveko.presentationtweaks.skyfade.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.framegraph.FrameGraphBuilder;
import com.mojang.blaze3d.framegraph.FramePass;
import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.ResourceHandle;
import io.github.hiveko.presentationtweaks.skyfade.CloudTexture;
import io.github.hiveko.presentationtweaks.skyfade.SkyFade;
import io.github.hiveko.presentationtweaks.skyfade.SkyGl;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.renderer.CloudRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Adds a step to the frame between the sky and the terrain: at that point the main colour buffer holds
 * the finished sky (with everything other mods drew into it) and nothing else, and it is copied.
 *
 * <p>For the smooth way of showing clouds through the fade, the same step also draws the clouds into a picture of their
 * own ({@link CloudTexture}). The game plans all steps of a frame first and runs them afterwards, so the values it
 * planned its clouds with are known by then: they are noted where it adds its cloud step, which it only does when
 * clouds are on and their colour is not invisible.
 */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
    @Shadow
    @Final
    private LevelTargetBundle targets;

    @Shadow
    @Final
    private CloudRenderer cloudRenderer;

    /** Draws the clouds the way the game planned them for this frame; null until it has, or when it draws none. */
    @Unique
    private Runnable skyFade$clouds;

    @Inject(method = "renderLevel",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/LevelRenderer;addMainPass(Lcom/mojang/blaze3d/framegraph/FrameGraphBuilder;Lnet/minecraft/client/renderer/culling/Frustum;Lorg/joml/Matrix4fc;Lcom/mojang/blaze3d/buffers/GpuBufferSlice;ZLnet/minecraft/client/renderer/state/level/LevelRenderState;Lnet/minecraft/client/DeltaTracker;Lnet/minecraft/util/profiling/ProfilerFiller;Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;)V"))
    private void skyFade$copySky(CallbackInfo ci, @Local FrameGraphBuilder frame,
                                 @Local(argsOnly = true) GpuBufferSlice terrainFog) {
        CloudTexture.newFrame();
        this.skyFade$clouds = null;
        if (!SkyFade.active()) return;
        FramePass pass = frame.addPass("sky_fade_copy_sky");
        this.targets.main = pass.readsAndWrites(this.targets.main);
        ResourceHandle<RenderTarget> main = this.targets.main;
        pass.executes(() -> {
            RenderTarget target = main.get();
            if (target.getColorTexture() instanceof GlTexture color) {
                SkyGl.copyFromTexture(color.glId(), target.width, target.height);
            }
            CloudTexture.draw(target, terrainFog, this.skyFade$clouds);
        });
    }

    @Inject(method = "addCloudsPass", at = @At("HEAD"), require = 0)
    private void skyFade$noteClouds(FrameGraphBuilder frame, CloudStatus status, Vec3 camera, long gameTime, float partialTick,
                                    int color, float height, int range, CallbackInfo ci) {
        this.skyFade$clouds = () -> this.cloudRenderer.render(color, status, height, range, camera, gameTime, partialTick);
    }
}
