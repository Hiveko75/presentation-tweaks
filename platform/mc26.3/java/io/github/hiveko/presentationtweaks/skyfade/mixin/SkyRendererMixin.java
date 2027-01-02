package io.github.hiveko.presentationtweaks.skyfade.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import io.github.hiveko.presentationtweaks.skyfade.HorizonRenderer;
import io.github.hiveko.presentationtweaks.skyfade.SkyExtras;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Draws Sky Fade's horizon cover into the Overworld sky, right after the game's sun, moon
 * and stars (so the cover can hide them below the horizon) and inside the game's own sky pass.
 */
@Mixin(SkyRenderer.class)
public abstract class SkyRendererMixin {
    @Shadow
    @Final
    private RenderTarget renderTarget;

    @Inject(method = "render", require = 0,
            at = @At(value = "INVOKE", shift = At.Shift.AFTER,
                    target = "Lnet/minecraft/client/renderer/SkyRenderer;renderSunMoonAndStars(Lcom/mojang/renderpearl/api/commands/RenderPass;Lcom/mojang/blaze3d/vertex/PoseStack;FFFLnet/minecraft/world/level/MoonPhase;FF)V"))
    private void skyFade$horizon(GpuBufferSlice fog, SkyRenderState state, CallbackInfo ci, @Local RenderPass pass) {
        float sunAngle = state.sunAngle;
        if (SkyExtras.waitsForHaze(() -> HorizonRenderer.draw(this.renderTarget, sunAngle))) return;
        HorizonRenderer.draw(pass, sunAngle);
    }
}
