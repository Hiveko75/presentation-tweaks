package io.github.hiveko.presentationtweaks.skyfade;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import java.util.OptionalDouble;
import java.util.OptionalInt;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.vertex.VertexFormat;
import io.github.hiveko.presentationtweaks.Tweaks;
import io.github.hiveko.presentationtweaks.skyfade.config.SkyFadeConfig;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.util.ARGB;
import net.minecraft.world.level.material.FogType;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * What Sky Fade draws into the sky itself, right after the game's sun, moon and stars:
 *
 * <ul>
 * <li>the horizon cover: the sky from just below the horizon downwards in the fog colour, with a soft
 * edge, so sun, moon and stars do not show below the horizon (higher under water and below the world,
 * where the sky should not shine through);</li>
 * </ul>
 *
 * <p>It is part of the sky picture the terrain fades into. It is drawn with the game's own
 * pipeline for the sunrise glow (coloured triangles, blended, no depth), as small fans on a cylinder
 * around the camera; the band heights are set with the transform, so the meshes are made once.
 * Not drawn while an Iris shader pack is in use (the shader pack draws its own sky); Voxy does not
 * matter here.
 *
 * <p>Minecraft 1.21.11 (like 26.1.2): the game draws each part of the sky in its own render pass, so this opens one more
 * on the main render target, right after the sun, moon and stars (SkyRendererMixin). Same drawing as in
 * the 26.3 jar, Distant Horizons parts included.
 */
public final class SkyExtras {
    private static final int SEGMENTS = 16;
    private static final int ROWS = 3;
    private static final int FANS = SEGMENTS * ROWS;
    private static final float RADIUS = 50f;
    private static final float BOWL_DEPTH = 4f;

    private static final CoverState STATE = new CoverState();

    private static float fogR = 0.7f, fogG = 0.8f, fogB = 1f;
    private static boolean underWater;
    private static boolean belowWorld;
    /** The world of the last frame, held weakly: a world that was left is not kept in memory. */
    private static WeakReference<Object> lastLevel = new WeakReference<>(null);
    private static long lastFrame;

    /** Band going down from y = 0 (clear) to y = -1 (solid). */
    private static GpuBuffer bandDown;
    /** Solid bowl below y = 0. */
    private static GpuBuffer bowl;
    private static boolean failed;

    private SkyExtras() {}

    /**
     * For the Voxy hook: true while the game's plain distance fog is in charge, that is in the Overworld, with the
     * camera out of water, lava and powder snow, and the viewer not blinded or in darkness. Also true when this has
     * not been looked at for two seconds (the fog hook did not run), so the hook then works as it did before.
     */
    public static boolean plainFog() {
        return plainFog || System.nanoTime() - plainFogAt > 2_000_000_000L;
    }

    private static volatile boolean plainFog = true;
    private static volatile long plainFogAt;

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
    public static void fog(Camera camera, ClientLevel level, FogData fog, org.joml.Vector4f color) {
        notePlainFog(camera, level);
        if (camera == null || level == null || fog == null || color == null) return;
        restoreBiomeFog(fog);
        fogR = color.x();
        fogG = color.y();
        fogB = color.z();
        underWater = camera.getFluidInCamera() == FogType.WATER;
        belowWorld = camera.position().y < level.getMinY();
        if (level != lastLevel.get()) {
            lastLevel = new WeakReference<>(level);
            STATE.reset();
        }
    }

    /** Draws the horizon cover onto the sky. {@code sunAngle} in radians, 0 at noon. */
    public static void draw(float sunAngle) {
        if (failed || !Tweaks.skyFade() || SkyFade.shaderPack()) return;
        // With Atmospherics on: the cover only together with the terrain
        // fade, which runs while Voxy is off (the cover is what the edge fades into below the horizon).
        boolean atmospherics = SkyFade.atmospherics();
        boolean cover = SkyFadeConfig.horizonCover() && (!atmospherics || SkyFade.active());
        if (!cover) return;
        try {
            long now = System.nanoTime();
            float seconds = lastFrame == 0 ? 0f : (now - lastFrame) / 1.0e9f;
            lastFrame = now;

            if (belowWorld) STATE.cover(15f, 10f, seconds);
            else if (underWater) STATE.cover(40f, 20f, seconds);
            else STATE.cover(-1f, -8f, seconds);

            if (bandDown == null) build();

            Matrix4f base = new Matrix4f(RenderSystem.getModelViewMatrix()).scale(RADIUS);
            RenderTarget target = Minecraft.getInstance().getMainRenderTarget();
            // Minecraft 1.21.11 and 26.1.2 do not allow writing uniforms while a render pass is open ("Close the existing
            // render pass before performing additional commands"), so every transform is written first and the
            // pass only draws.
            List<Fan> fans = new ArrayList<>();
            {
                    float start = tan(STATE.coverStart);
                float end = tan(STATE.coverEnd);
                Vector4f fog = new Vector4f(fogR, fogG, fogB, 1f);
                fans(fans, bandDown, FANS, 4,
                        new Matrix4f(base).translate(0f, start, 0f).scale(1f, Math.max(1.0e-4f, start - end), 1f), fog);
                fans(fans, bowl, 1, SEGMENTS + 2, new Matrix4f(base).translate(0f, end, 0f), fog);
            }
            try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Sky Fade horizon",
                    target.getColorTextureView(), OptionalInt.empty(), target.getDepthTextureView(), OptionalDouble.empty())) {
                pass.setPipeline(RenderPipelines.SUNRISE_SUNSET);
                RenderSystem.bindDefaultUniforms(pass);
                for (Fan fan : fans) {
                    pass.setUniform("DynamicTransforms", fan.transform());
                    pass.setVertexBuffer(0, fan.buffer());
                    for (int i = 0; i < fan.count(); i++) {
                        pass.draw(i * fan.vertices(), fan.vertices());
                    }
                }
            }
        } catch (RuntimeException e) {
            failed = true;
            SkyFade.LOGGER.error("Sky Fade could not draw the horizon cover; it is off until the game restarts", e);
        }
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
    public static float[] dhBiomeFog() {
        if (dhFogAt == 0 || System.nanoTime() - dhFogAt > 1_000_000_000L) return null;
        return new float[] {dhFogStart, dhFogEnd};
    }

    private record Fan(GpuBuffer buffer, int count, int vertices, GpuBufferSlice transform) {}

    private static void fans(List<Fan> fans, GpuBuffer buffer, int count, int vertices, Matrix4f transform, Vector4f color) {
        GpuBufferSlice slice = RenderSystem.getDynamicUniforms().writeTransform(transform, color, new Vector3f(), new Matrix4f());
        fans.add(new Fan(buffer, count, vertices, slice));
    }

    private static float tan(float degrees) {
        return (float) Math.tan(Math.toRadians(degrees));
    }

    /** Opacity across a band: 0 at one edge, 1 at the other, flat at both ends. */
    private static float ease(float u) {
        return u * u * (3f - 2f * u);
    }

    private static void build() {
        bandDown = band(false, false);
        bowl = bowl();
    }

    /**
     * A band on a cylinder of radius 1 as one small fan (a quad) per piece. The corners are ordered so
     * that each piece faces the camera in the middle, as the game's sunrise fan does.
     */
    private static GpuBuffer band(boolean up, boolean oneSide) {
        int vertices = FANS * 4;
        try (ByteBufferBuilder bytes = ByteBufferBuilder.exactlySized(vertices * DefaultVertexFormat.POSITION_COLOR.getVertexSize())) {
            BufferBuilder builder = new BufferBuilder(bytes, VertexFormat.Mode.TRIANGLE_FAN, DefaultVertexFormat.POSITION_COLOR);
            for (int row = 0; row < ROWS; row++) {
                float u0 = row / (float) ROWS;
                float u1 = (row + 1) / (float) ROWS;
                float e0 = ease(u0);
                float e1 = ease(u1);
                float y0 = up ? u0 : -u0;
                float y1 = up ? u1 : -u1;
                for (int i = 0; i < SEGMENTS; i++) {
                    double a = (up ? i : i + 1) * (Math.PI * 2.0 / SEGMENTS);
                    double b = (up ? i + 1 : i) * (Math.PI * 2.0 / SEGMENTS);
                    float ax = (float) Math.cos(a), az = (float) Math.sin(a);
                    float bx = (float) Math.cos(b), bz = (float) Math.sin(b);
                    // One-sided bands: full towards +x (where cos is 1), nothing from the sides on.
                    float wa = oneSide ? Math.max(0f, ax) : 1f;
                    float wb = oneSide ? Math.max(0f, bx) : 1f;
                    builder.addVertex(ax, y0, az).setColor(ARGB.white(e0 * wa));
                    builder.addVertex(bx, y0, bz).setColor(ARGB.white(e0 * wb));
                    builder.addVertex(bx, y1, bz).setColor(ARGB.white(e1 * wb));
                    builder.addVertex(ax, y1, az).setColor(ARGB.white(e1 * wa));
                }
            }
            return upload(builder, (up ? "Sky Fade band up" : "Sky Fade band down") + (oneSide ? " (one side)" : ""));
        }
    }

    /** A solid fan from straight below up to a rim at y = 0. */
    private static GpuBuffer bowl() {
        int vertices = SEGMENTS + 2;
        try (ByteBufferBuilder bytes = ByteBufferBuilder.exactlySized(vertices * DefaultVertexFormat.POSITION_COLOR.getVertexSize())) {
            BufferBuilder builder = new BufferBuilder(bytes, VertexFormat.Mode.TRIANGLE_FAN, DefaultVertexFormat.POSITION_COLOR);
            int solid = ARGB.white(1f);
            builder.addVertex(0f, -BOWL_DEPTH, 0f).setColor(solid);
            for (int i = SEGMENTS; i >= 0; i--) {
                double a = i * (Math.PI * 2.0 / SEGMENTS);
                builder.addVertex((float) Math.cos(a), 0f, (float) Math.sin(a)).setColor(solid);
            }
            return upload(builder, "Sky Fade bowl");
        }
    }

    private static GpuBuffer upload(BufferBuilder builder, String name) {
        try (MeshData mesh = builder.buildOrThrow()) {
            return RenderSystem.getDevice().createBuffer(() -> name, GpuBuffer.USAGE_VERTEX, mesh.vertexBuffer());
        }
    }

}
