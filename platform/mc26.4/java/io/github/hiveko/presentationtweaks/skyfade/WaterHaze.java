package io.github.hiveko.presentationtweaks.skyfade;

import com.mojang.renderpearl.api.commands.RenderPass;
import io.github.hiveko.presentationtweaks.Tweaks;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.world.level.material.FogType;

/**
 * 26.4 with Atmospherics: its horizon haze stays below the game's cover while the camera is under water.
 *
 * <p>Under water the game covers the lower sky in the colour of the water fog. Atmospherics, with its setting "Haze in
 * horizon" (on at first), keeps its haze and a low sun or moon back and draws them after that cover, without asking for
 * water. They then shine through wherever no terrain hides the sky. Here the layer it keeps back is drawn right before
 * the cover, as its other setting "Haze in fog" does, and Atmospherics finds nothing left to draw afterwards. Above the
 * water nothing changes. Read in Atmospherics 2.6.9 for 26.4.
 */
public final class WaterHaze {
    private static final String LAYER = "com.beash.atmospherics.render.CelestialSkyLayer";

    private WaterHaze() {}

    /** Atmospherics' step, looked up when it is first asked for. Null when it is not there, or after a failure. */
    private static final class Layer {
        private static MethodHandle drawPending = find();

        private static MethodHandle find() {
            try {
                return MethodHandles.publicLookup().findVirtual(Class.forName(LAYER),
                        "atmospherics$drawPendingHorizonLayer", MethodType.methodType(void.class, RenderPass.class));
            } catch (ReflectiveOperationException | LinkageError e) {
                SkyFade.LOGGER.warn("Atmospherics' horizon haze could not be reached; it can show under water ({})", e.toString());
                return null;
            }
        }
    }

    /** Called right before the game draws its cover into the Overworld sky. */
    public static void beforeCover(SkyRenderer sky, RenderPass pass) {
        if (!Tweaks.skyFade() || !underWater() || !SkyFade.atmospherics() || SkyFade.shaderPack()) return;
        MethodHandle draw = Layer.drawPending;
        if (draw == null || !draw.type().parameterType(0).isInstance(sky)) return;
        try {
            draw.invoke(sky, pass);
        } catch (Throwable e) {
            Layer.drawPending = null;
            SkyFade.LOGGER.warn("Atmospherics' horizon haze could not be drawn early; it can show under water", e);
        }
    }

    /** The same question the game asks before it raises its cover. */
    private static boolean underWater() {
        return Minecraft.getInstance().gameRenderer.mainCamera().getFogType() == FogType.WATER;
    }
}
