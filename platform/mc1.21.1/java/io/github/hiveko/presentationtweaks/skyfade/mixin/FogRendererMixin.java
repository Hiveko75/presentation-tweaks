package io.github.hiveko.presentationtweaks.skyfade.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import io.github.hiveko.presentationtweaks.skyfade.SkyExtras;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Tells Sky Fade the fog colour of this frame and where the camera is (under water, below the world),
 * for the horizon cover. Minecraft 1.21.1 works the colour out once per frame in
 * FogRenderer.setupColor and keeps it in three static fields; this reads them when it has finished.
 *
 * <p>Also notes the distances of the terrain's fog as the game set them. The priority is below the usual 1000, so
 * this runs before Distant Horizons' own hook at the same place, which replaces them.
 */
@Mixin(value = FogRenderer.class, priority = 900)
public abstract class FogRendererMixin {
    @Shadow private static float fogRed;
    @Shadow private static float fogGreen;
    @Shadow private static float fogBlue;

    @Inject(method = "setupColor", at = @At("TAIL"), require = 0)
    private static void skyFade$fog(Camera camera, float partialTick, ClientLevel level, int renderDistance,
                                    float darkenWorldAmount, CallbackInfo ci) {
        SkyExtras.fog(camera, level, fogRed, fogGreen, fogBlue);
    }

    @Inject(method = "setupFog", at = @At("TAIL"), require = 0)
    private static void skyFade$distances(Camera camera, FogRenderer.FogMode mode, float viewDistance, boolean thick,
                                          float partialTick, CallbackInfo ci) {
        if (mode != FogRenderer.FogMode.FOG_TERRAIN) return;
        SkyExtras.gameFog(RenderSystem.getShaderFogStart(), RenderSystem.getShaderFogEnd(), viewDistance);
    }
}
