package io.github.hiveko.presentationtweaks.skyfade;

import io.github.hiveko.presentationtweaks.Tweaks;
import io.github.hiveko.presentationtweaks.skyfade.config.SkyFadeConfig;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.world.level.material.FogType;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/** Horizon colour, camera fog and Distant Horizons state for the FogData renderers. */
public final class SkyExtras {
    private static final CoverState STATE = new CoverState();

    private static float fogR = 0.7f, fogG = 0.8f, fogB = 1f;
    private static boolean underWater;
    private static boolean belowWorld;
    private static long lastFrame = 0L;

    private static volatile boolean plainFog = true;
    private static volatile long plainFogAt = 0L;

    private SkyExtras() {}

    /**
     * For the Voxy hook: true while the game's plain distance fog is in charge, that is in the Overworld, with the
     * camera out of water, lava and powder snow, and the viewer not blinded or in darkness. Also true when this has
     * not been looked at for two seconds (the fog hook did not run), so the hook then works as it did before.
     */
    public static boolean plainFog() {
        return plainFog || System.nanoTime() - plainFogAt > 2_000_000_000L;
    }

    private static void notePlainFog(Camera camera, ClientLevel level) {
        if (camera == null || level == null) return;
        boolean plain = camera.getFluidInCamera() == FogType.NONE && level.dimension() == Level.OVERWORLD;
        if (plain) {
            Entity viewer = Minecraft.getInstance().getCameraEntity();
            // only a living viewer can have these effects; a camera on anything else sees the plain fog
            plain = viewer != null && !(viewer instanceof LivingEntity living
                    && (living.hasEffect(MobEffects.BLINDNESS) || living.hasEffect(MobEffects.DARKNESS)));
        }
        plainFog = plain;
        plainFogAt = System.nanoTime();
    }

    /** Called with the fog the game set up for this frame. */
    public static void fog(Camera camera, ClientLevel level, FogData fog, org.joml.Vector4fc color) {
        notePlainFog(camera, level);
        if (camera == null || level == null || fog == null || color == null) return;
        update(level, fog, color, camera.getFluidInCamera() == FogType.WATER, camera.position().y < level.getMinY());
    }

    /** Retain only the level identity, fog and camera state needed for the horizon pass. */
    static void update(Object level, FogData fog, org.joml.Vector4fc color, boolean water, boolean below) {
        restoreBiomeFog(fog);
        fogR = color.x();
        fogG = color.y();
        fogB = color.z();
        underWater = water;
        belowWorld = below;
        STATE.enterLevel(level);
    }

    /** Fog distances above this are another mod's "no fog" (Distant Horizons uses about 4e14). */
    private static final float NO_FOG = 1.0e10f;
    private static boolean biomeFogNoted;
    private static float biomeFogStart, biomeFogEnd;
    private static float dhFogStart, dhFogEnd;
    private static long dhFogAt;

    /** The normal fog distances for the open air, as the game worked them out this frame. */
    public static void biomeFog(float start, float end) {
        biomeFogStart = start;
        biomeFogEnd = end;
        biomeFogNoted = true;
    }

    /**
     * Distant Horizons removes all of the game's fog while it renders. With "biome fog with Distant
     * Horizons" on, the normal fog is put back on the real terrain here (the render distance fog stays
     * removed) and the same distances are kept for Distant Horizons' own fog ({@link #dhBiomeFog()}),
     * so the fog runs on from the real terrain into the distant terrain.
     */
    private static void restoreBiomeFog(FogData fog) {
        boolean noted = biomeFogNoted;
        biomeFogNoted = false;
        // set again below when the fog is put back this time; otherwise Distant Horizons keeps its own fog at once
        dhFogAt = 0;
        if (!noted || !SkyFadeConfig.dhBiomeFog()) return;
        if (fog.environmentalStart < NO_FOG || biomeFogStart >= NO_FOG || biomeFogEnd >= NO_FOG) return;
        if (!(biomeFogEnd > biomeFogStart)) return;
        fog.environmentalStart = biomeFogStart;
        fog.environmentalEnd = biomeFogEnd;
        dhFogStart = biomeFogStart;
        dhFogEnd = biomeFogEnd;
        dhFogAt = System.nanoTime();
    }

    /** Start and end (blocks) of the biome fog to give to Distant Horizons, or null when there is none right now. */
    public static FogRange dhBiomeFog() {
        if (dhFogAt == 0 || System.nanoTime() - dhFogAt > 1_000_000_000L) return null;
        return new FogRange(dhFogStart, dhFogEnd);
    }

    private static boolean skyEndSeen;
    private static Runnable waiting;

    /**
     * True when the cover has to wait for the end of the sky: the camera is under water and Atmospherics is on. That
     * mod draws its horizon haze after the sun and the moon, so after the cover's usual place, and does not ask for
     * water; the bright haze then showed wherever no terrain hides the sky. The drawing is kept for {@link #skyEnd()}.
     * Without that hook (it has not run yet) the cover stays where it was.
     */
    public static boolean waitsForHaze(Runnable draw) {
        if (!skyEndSeen || !underWater || !SkyFade.atmospherics()) return false;
        waiting = draw;
        return true;
    }

    /** The Overworld sky is finished, with everything other mods drew into it. */
    public static void skyEnd() {
        skyEndSeen = true;
        Runnable draw = waiting;
        waiting = null;
        if (draw != null) draw.run();
    }

    private static boolean failed = false;

    static boolean prepare() {
        if (failed || !Tweaks.skyFade() || SkyFade.shaderPack()) return false;
        if (!SkyFadeConfig.horizonCover() || (SkyFade.atmospherics() && !SkyFade.active())) return false;
        long now = System.nanoTime();
        float seconds = lastFrame == 0 ? 0f : (now - lastFrame) / 1.0e9f;
        lastFrame = now;
        if (belowWorld) STATE.cover(15f, 10f, seconds);
        else if (underWater) STATE.cover(40f, 20f, seconds);
        else STATE.cover(-1f, -8f, seconds);
        return true;
    }

    static void failed(RuntimeException e) {
        failed = true;
        SkyFade.LOGGER.error("Could not draw the sky cover. Sky Fade will skip it until restart.", e);
    }

    static Vector4f colour() {
        return new Vector4f(fogR, fogG, fogB, 1f);
    }

    static Matrix4f bandTransform(Matrix4f base) {
        float start = tan(STATE.coverStart);
        return new Matrix4f(base).translate(0f, start, 0f).scale(1f, Math.max(1.0e-4f, start - tan(STATE.coverEnd)), 1f);
    }

    static Matrix4f bowlTransform(Matrix4f base) {
        return new Matrix4f(base).translate(0f, tan(STATE.coverEnd), 0f);
    }

    private static float tan(float degrees) {
        return (float) Math.tan(Math.toRadians(degrees));
    }
}
