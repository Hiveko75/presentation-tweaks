package io.github.hiveko.presentationtweaks.halo;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.world.level.material.FogType;

/** What the sun and moon halo asks of Minecraft 1.21.1. */
public final class HaloGame {
    private HaloGame() {}

    /** This frame's sky, or null where the game draws no sun and no moon. The moon is always opposite the sun here. */
    public static HaloSky sky(Minecraft mc) {
        ClientLevel level = mc.level;
        Camera camera = mc.gameRenderer.getMainCamera();
        if (level == null || camera.getFluidInCamera() != FogType.NONE
                || level.effects().skyType() != DimensionSpecialEffects.SkyType.NORMAL) return null;
        float partial = camera.getPartialTickTime();
        float sun = level.getSunAngle(partial);
        return new HaloSky(sun, sun + (float) Math.PI, 1f - level.getRainLevel(partial),
                HaloSky.moonLight(level.getMoonPhase()), camera.rotation(), camera.getPosition());
    }
}
