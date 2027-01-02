package io.github.hiveko.presentationtweaks.halo;

import io.github.hiveko.presentationtweaks.TweaksSettings;
import io.github.hiveko.presentationtweaks.fxaa.ShaderPacks;
import net.minecraft.client.Minecraft;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The sun and moon halo ({@code sun_moon_halo}): a wide, soft light around the sun, and a similar but much fainter one
 * around the moon. It lies over the finished world picture, so the sky and the clouds in front of it brighten
 * together. (Hiveko, 2 January 2027, after comparing a wide halo with the bloom, which reaches only a few degrees
 * around the sun.)
 * <p>
 * The light depends on the angle between a pixel and the sun, so it looks the same at every screen size and field of
 * view. It is added in the last step of the picture, the one that also does the anti-aliasing and the bloom
 * (shaders/include/sky_halo.glsl), and needs no pass of its own while one of those is on.
 * <p>
 * It fades when blocks cover the sun (see {@link Cover}), when it rains and while the sun sets. The moon's follows
 * its phase and waits for the night. No halo in a dimension without this sky, with the camera in a liquid, with Blindness or
 * Darkness, and with a shader pack. Render thread only.
 */
public final class SkyHalo {
    public static final String KEY = "sun_moon_halo";
    /** The shader's block: seven rows of four floats. */
    public static final int FLOATS = 28;

    /**
     * How much of the way to white a colour goes right at the sun, by day and while it is low. Hiveko chose the day's
     * from a picture on 2 January 2027; the low sun's is a guess.
     */
    private static final Vector3f DAY = new Vector3f(1.00f, 0.82f, 0.50f);
    private static final Vector3f LOW = new Vector3f(1.00f, 0.56f, 0.26f);
    /** The light added right at a full moon. */
    private static final Vector3f MOON = new Vector3f(0.070f, 0.090f, 0.120f);
    /** Below this a halo cannot be seen in any picture. */
    private static final float NOTHING = 0.001f;

    /** No halo in this frame. */
    private static final float[] NONE = {};

    private static volatile boolean on = true;
    private static final Frames FRAMES = new Frames();
    private static final Cover SUN = new Cover(), MOON_COVER = new Cover();

    /** What is kept from one frame to the next. */
    private static final class Frames {
        private final Matrix4f projection = new Matrix4f();
        private boolean projectionKnown;
        /** A frame came without its projection, so the halo cannot be placed: the bloom keeps the sun and the moon. */
        private boolean unplaced;
        private long lastTime;
    }

    private SkyHalo() {}

    public static void reload() {
        on = !"false".equalsIgnoreCase(TweaksSettings.get(KEY, "true").trim());
    }

    public static boolean on() { return on; }

    /** Whether the halo takes the place of the sun's and the moon's bloom. */
    public static boolean replacesBloom() { return on && !FRAMES.unplaced; }

    /** Whether this frame may have a halo at all. */
    public static boolean wanted() { return on && !ShaderPacks.inUse(); }

    /** The projection the world of this frame is drawn with, with the view's sway, so the halo stays on the sun. */
    public static void projection(Matrix4f used) {
        FRAMES.projection.set(used);
        FRAMES.projectionKnown = true;
    }

    /** The shader's values for this frame, empty when there is no halo to draw. {@code sky}: null for no such sky. */
    public static float[] frame(HaloSky sky, Minecraft mc) {
        boolean known = FRAMES.projectionKnown;
        FRAMES.projectionKnown = false;
        if (!on || sky == null || mc.level == null || blinded(mc) || !wanted()) return NONE;
        FRAMES.unplaced = !known;
        float[] values = known ? rays(FRAMES.projection) : NONE;
        if (values.length == 0) return NONE;

        long now = System.nanoTime();
        float seconds = Math.min(Math.max((now - FRAMES.lastTime) / 1e9f, 0f), 0.25f);
        FRAMES.lastTime = now;
        Vector3f sun = direction(sky.sunAngle());
        Vector3f moon = direction(sky.moonAngle());
        float sunLight = sunLight(sun.y, sky.clear());
        float moonLight = moonLight(moon.y, sun.y, sky.clear(), sky.moonLight());
        // a halo that is not there needs no look at the blocks
        float reach = Math.min(Math.max(mc.options.getEffectiveRenderDistance() * 16f, 64f), 512f);
        if (sunLight > 0f) sunLight *= SUN.look(sun, seconds, to -> clear(mc, sky.eye(), to, reach));
        if (moonLight > 0f) moonLight *= MOON_COVER.look(moon, seconds, to -> clear(mc, sky.eye(), to, reach));
        if (sunLight < NOTHING && moonLight < NOTHING) return NONE;

        Quaternionf view = new Quaternionf(sky.orientation()).conjugate();
        put(values, 12, view.transform(new Vector3f(sun)), sunColour(sun.y).mul(sunLight));
        put(values, 20, view.transform(new Vector3f(moon)), new Vector3f(MOON).mul(moonLight));
        values[3] = 1f;
        return values;
    }

    private static void put(float[] values, int at, Vector3f body, Vector3f light) {
        values[at] = body.x;
        values[at + 1] = body.y;
        values[at + 2] = body.z;
        values[at + 4] = light.x;
        values[at + 5] = light.y;
        values[at + 6] = light.z;
    }

    /**
     * The direction a pixel looks in, as a sum the shader can make: the middle's ray, plus the pixel's place across
     * (-1 to 1) times the second, plus its place up times the third. Read from the inverse projection where it
     * reaches infinity, which is the same for every depth range the game uses. Empty without such a point.
     */
    static float[] rays(Matrix4f projection) {
        Matrix4f inverse = new Matrix4f(projection).invert();
        if (!inverse.isFinite() || Math.abs(inverse.m23()) < 1e-9f) return NONE;
        float infinity = -inverse.m33() / inverse.m23();
        float[] values = new float[FLOATS];
        values[0] = inverse.m20() * infinity + inverse.m30();
        values[1] = inverse.m21() * infinity + inverse.m31();
        values[2] = inverse.m22() * infinity + inverse.m32();
        values[4] = inverse.m00();
        values[5] = inverse.m01();
        values[6] = inverse.m02();
        values[8] = inverse.m10();
        values[9] = inverse.m11();
        values[10] = inverse.m12();
        return values;
    }

    /** Where in the world's sky the game draws a body that has turned this far: from the east over the top to the west. */
    static Vector3f direction(float angle) {
        return new Vector3f((float) -Math.sin(angle), (float) Math.cos(angle), 0f);
    }

    /** How strong the sun's halo is, 0 to 1, by the sun's height (-1 to 1) and the weather. It goes down with the sun. */
    static float sunLight(float height, float clear) {
        return step(-0.08f, 0.08f, height) * clamp(clear);
    }

    /** The sun's light turns from orange near the horizon to a warm white higher up. */
    static Vector3f sunColour(float height) {
        return new Vector3f(LOW).lerp(DAY, step(0.05f, 0.45f, height));
    }

    /** The same for the moon, whose light also waits for the sun to be gone. */
    static float moonLight(float height, float sunHeight, float clear, float lit) {
        return step(-0.08f, 0.08f, height) * (1f - step(-0.15f, 0.10f, sunHeight)) * clamp(clear) * clamp(lit);
    }

    /** The lit part of the moon for the game's eight phases, 0 the full moon and 4 the new moon. */
    public static float litPart(int phase) {
        return Math.abs(Math.floorMod(phase, 8) - 4) / 4f;
    }

    static float step(float from, float to, float value) {
        float t = clamp((value - from) / (to - from));
        return t * t * (3f - 2f * t);
    }

    private static float clamp(float value) { return Math.min(Math.max(value, 0f), 1f); }

    /** With these effects the game draws no sky. */
    private static boolean blinded(Minecraft mc) {
        return mc.getCameraEntity() instanceof LivingEntity living
                && (living.hasEffect(MobEffects.BLINDNESS) || living.hasEffect(MobEffects.DARKNESS));
    }

    /** Whether no block the eye cannot look through is in the way. Glass lets the light through. */
    private static boolean clear(Minecraft mc, Vec3 eye, Vector3f to, float reach) {
        Vec3 end = eye.add(to.x * reach, to.y * reach, to.z * reach);
        return mc.level.clip(new ClipContext(eye, end, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE,
                CollisionContext.empty())).getType() == HitResult.Type.MISS;
    }
}
