package io.github.hiveko.presentationtweaks.skyfade;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import io.github.hiveko.presentationtweaks.Tweaks;
import io.github.hiveko.presentationtweaks.skyfade.compat.AtmosphereAirFog;
import io.github.hiveko.presentationtweaks.skyfade.config.SkyFadeConfig;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.level.material.FogType;
import org.joml.Matrix4f;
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
 * shader for the sunrise glow (coloured triangles, blended, no depth), as small pieces on a cylinder
 * around the camera; the band heights are set with the transform, so the meshes are made once.
 * Not drawn while an Iris shader pack is in use (the shader pack draws its own sky); Voxy does not
 * matter here.
 *
 * <p>Minecraft 1.21.1: the sky is drawn straight into the main framebuffer, so this draws there too, right
 * after the sun, moon and stars (SkyRendererMixin, inside LevelRenderer.renderSky), with the game's
 * position-colour shader and one static vertex buffer per shape. Same shapes and colours as in the 26.x
 * jars. The biome fog for Distant Horizons works in its own way here ({@link #terrainFog}).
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
    private static VertexBuffer bandDown;
    /** Solid bowl below y = 0. */
    private static VertexBuffer bowl;
    private static boolean failed;

    private SkyExtras() {}

    /** Called with the fog colour the game set up for this frame (FogRenderer.setupColor). */
    public static void fog(Camera camera, ClientLevel level, float red, float green, float blue) {
        if (camera == null || level == null) return;
        fogR = red;
        fogG = green;
        fogB = blue;
        underWater = camera.getFluidInCamera() == FogType.WATER;
        belowWorld = camera.getPosition().y < level.getMinBuildHeight();
        if (level != lastLevel.get()) {
            lastLevel = new WeakReference<>(level);
            STATE.reset();
        }
    }

    /**
     * Draws the horizon cover onto the sky. {@code modelView} is the camera rotation the sky
     * is drawn with, {@code sunAngle} in radians, 0 at noon.
     */
    public static void draw(Matrix4f modelView, Matrix4f projection, float sunAngle) {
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

            Matrix4f base = new Matrix4f(modelView).scale(RADIUS);
            List<Fan> fans = new ArrayList<>();
            {
                    float start = tan(STATE.coverStart);
                float end = tan(STATE.coverEnd);
                Vector4f fog = new Vector4f(fogR, fogG, fogB, 1f);
                fans(fans, bandDown, FANS, 4,
                        new Matrix4f(base).translate(0f, start, 0f).scale(1f, Math.max(1.0e-4f, start - end), 1f), fog);
                fans(fans, bowl, 1, SEGMENTS + 2, new Matrix4f(base).translate(0f, end, 0f), fog);
            }
            // Blended over the sky, both sides of each piece; the game keeps depth writing off for the sky.
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableCull();
            ShaderInstance shader = GameRenderer.getPositionColorShader();
            try {
                for (Fan fan : fans) {
                    Vector4f c = fan.color();
                    RenderSystem.setShaderColor(c.x(), c.y(), c.z(), c.w());
                    fan.buffer().bind();
                    fan.buffer().drawWithShader(fan.transform(), projection, shader);
                }
            } finally {
                VertexBuffer.unbind();
                RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
                RenderSystem.enableCull();
            }
        } catch (RuntimeException e) {
            failed = true;
            SkyFade.LOGGER.error("Sky Fade could not draw the horizon cover; it is off until the game restarts", e);
        }
    }

    /** Fog distances above this are another mod's "no fog" (Distant Horizons uses about 4e14). */
    private static final float NO_FOG = 1.0e10f;
    private static boolean gameFogNoted;
    private static float gameFogStart, gameFogEnd, gameFogView;
    private static float dhFogStart, dhFogEnd;
    private static long dhFogAt;

    /** The fog the game has just set up for the terrain, before Distant Horizons takes it away (FogRenderer.setupFog). */
    public static void gameFog(float start, float end, float viewDistance) {
        gameFogStart = start;
        gameFogEnd = end;
        gameFogView = viewDistance;
        gameFogNoted = true;
    }

    /**
     * Called once a frame when the fog for the terrain is set. Distant Horizons removes the game's fog while it
     * renders. With "biome fog with Distant Horizons" on, its distant terrain gets the fog of the open air here, so
     * that the fog runs on from the real terrain ({@link #dhBiomeFog()}).
     *
     * <p>Minecraft 1.21.1 has a single fog. In the open air that is the one that hides the edge of the render distance,
     * and it stays removed. Two others count: thick fog (the Nether, some boss fights, a fog mod), which is put back
     * on the real terrain, and the one Atmosphere Tweaks draws besides the game's, which was never gone from there.
     * With both, Distant Horizons gets the one that ends nearer.
     */
    public static void terrainFog() {
        boolean noted = gameFogNoted;
        gameFogNoted = false;
        dhFogAt = 0;
        if (!noted || !SkyFadeConfig.dhBiomeFog() || RenderSystem.getShaderFogStart() < NO_FOG) return;
        boolean thick = gameFogEnd > gameFogStart && gameFogEnd < NO_FOG && !edgeFog(gameFogStart, gameFogEnd, gameFogView);
        if (thick) {
            RenderSystem.setShaderFogStart(gameFogStart);
            RenderSystem.setShaderFogEnd(gameFogEnd);
        }
        float[] air = AtmosphereAirFog.distances();
        if (air != null && !(air[1] > air[0])) air = null;
        if (!thick && air == null) return;
        boolean fromAir = air != null && (!thick || air[1] < gameFogEnd);
        dhFogStart = fromAir ? air[0] : gameFogStart;
        dhFogEnd = fromAir ? air[1] : gameFogEnd;
        dhFogAt = System.nanoTime();
    }

    /** The fog at the edge of the render distance ends there and is narrow (the game's: at most an eighth of the way). */
    static boolean edgeFog(float start, float end, float viewDistance) {
        return end >= 0.95f * viewDistance && end - start < 0.25f * end;
    }

    /** Start and end (blocks) of the fog to give to Distant Horizons, or null when there is none right now. */
    public static float[] dhBiomeFog() {
        if (dhFogAt == 0 || System.nanoTime() - dhFogAt > 1_000_000_000L) return null;
        return new float[] {dhFogStart, dhFogEnd};
    }

    private record Fan(VertexBuffer buffer, Matrix4f transform, Vector4f color) {}

    /** One shape with its transform and colour ({@code count} and {@code vertices} only matter in the 26.x jars). */
    private static void fans(List<Fan> fans, VertexBuffer buffer, int count, int vertices, Matrix4f transform, Vector4f color) {
        fans.add(new Fan(buffer, transform, color));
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
     * A band on a cylinder of radius 1 as one quad per piece (the 26.x jars draw the same four corners as a
     * small fan). The corners are ordered so that each piece faces the camera in the middle.
     */
    private static VertexBuffer band(boolean up, boolean oneSide) {
        BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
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
                builder.addVertex(ax, y0, az).setColor(1f, 1f, 1f, e0 * wa);
                builder.addVertex(bx, y0, bz).setColor(1f, 1f, 1f, e0 * wb);
                builder.addVertex(bx, y1, bz).setColor(1f, 1f, 1f, e1 * wb);
                builder.addVertex(ax, y1, az).setColor(1f, 1f, 1f, e1 * wa);
            }
        }
        return upload(builder);
    }

    /** A solid fan from straight below up to a rim at y = 0. */
    private static VertexBuffer bowl() {
        BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_FAN, DefaultVertexFormat.POSITION_COLOR);
        builder.addVertex(0f, -BOWL_DEPTH, 0f).setColor(1f, 1f, 1f, 1f);
        for (int i = SEGMENTS; i >= 0; i--) {
            double a = i * (Math.PI * 2.0 / SEGMENTS);
            builder.addVertex((float) Math.cos(a), 0f, (float) Math.sin(a)).setColor(1f, 1f, 1f, 1f);
        }
        return upload(builder);
    }

    private static VertexBuffer upload(BufferBuilder builder) {
        VertexBuffer buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
        buffer.bind();
        buffer.upload(builder.buildOrThrow());
        VertexBuffer.unbind();
        return buffer;
    }

}
