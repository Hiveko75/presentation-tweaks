package io.github.hiveko.presentationtweaks.halo;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import io.github.hiveko.presentationtweaks.TweaksSettings;
import io.github.hiveko.presentationtweaks.fxaa.ShaderPacks;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class SkyHaloTest {
    private static final float QUARTER = (float) Math.PI / 2f;
    private static final float HALF = (float) Math.PI;

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void bodiesStandWhereTheGameTurnsThem() {
        for (float angle = -7f; angle < 7f; angle += 0.1f) {
            // the game's own order: a quarter to the west, then the body's angle, then its picture straight up
            var drawn = new Matrix4f().rotateY(-QUARTER).rotateX(angle).transformDirection(new Vector3f(0f, 1f, 0f));
            assertEquals(0f, drawn.distance(SkyHalo.direction(angle)), 1e-5f);
        }
    }

    @Test
    void raysMeetThePointsTheProjectionPutsThere() {
        for (boolean zeroToOne : new boolean[] {true, false}) {
            for (boolean reversed : new boolean[] {true, false}) {
                for (boolean sway : new boolean[] {true, false}) {
                    float near = reversed ? 800f : 0.05f, far = reversed ? 0.05f : 800f;
                    var projection = new Matrix4f().setPerspective(1.2f, 16f / 9f, near, far, zeroToOne);
                    if (sway) projection.translate(0.1f, -0.05f, 0f).rotateZ(0.1f).rotateX(0.05f).scale(1f, 1.3f, 1f);
                    float[] rays = SkyHalo.rays(projection);
                    for (var far100k : List.of(new Vector3f(0f, 0f, -1e5f), new Vector3f(5e4f, 2e4f, -1e5f),
                            new Vector3f(-7e4f, -3e4f, -1e5f))) {
                        var clip = projection.transform(new Vector4f(far100k, 1f));
                        float x = clip.x / clip.w, y = clip.y / clip.w;
                        var ray = new Vector3f(rays[0] + rays[4] * x + rays[8] * y, rays[1] + rays[5] * x + rays[9] * y,
                                rays[2] + rays[6] * x + rays[10] * y).normalize();
                        assertEquals(0f, ray.distance(new Vector3f(far100k).normalize()), 1e-3f,
                                zeroToOne + " " + reversed + " " + sway);
                    }
                }
            }
        }
        assertEquals(0, SkyHalo.rays(new Matrix4f().zero()).length);
        assertEquals(0, SkyHalo.rays(new Matrix4f()).length);
    }

    @Test
    void theLightFollowsHeightWeatherAndPhase() {
        assertEquals(1f, SkyHalo.sunLight(1f, 1f));
        assertEquals(0f, SkyHalo.sunLight(1f, 0f));
        assertEquals(0f, SkyHalo.sunLight(-0.1f, 1f));
        assertEquals(0.5f, SkyHalo.sunLight(0f, 1f), 1e-5f);
        assertEquals(1f, SkyHalo.moonLight(1f, -1f, 1f, 1f));
        assertEquals(0f, SkyHalo.moonLight(1f, 0.2f, 1f, 1f));
        assertEquals(0f, SkyHalo.moonLight(1f, -1f, 1f, 0f));
        assertEquals(0f, SkyHalo.moonLight(-0.2f, 0.2f, 1f, 1f));
        float[] phases = {1f, 0.75f, 0.5f, 0.25f, 0f, 0.25f, 0.5f, 0.75f};
        for (int phase = 0; phase < 8; phase++) assertEquals(phases[phase], SkyHalo.litPart(phase));
        // the sun is warmer while it is low
        var low = SkyHalo.sunColour(0f);
        var high = SkyHalo.sunColour(1f);
        assertTrue(low.z / low.x < high.z / high.x);
    }

    @Test
    void coverFadesWithTheShareOfFreePlaces() {
        var body = SkyHalo.direction(0.7f);
        for (int i = 0; i < 5; i++) {
            var place = Cover.place(body, i);
            assertEquals(1f, place.length(), 1e-5f);
            assertEquals(i == 0 ? 0f : 0.06f, place.distance(body), 1e-3f);
        }
        var cover = new Cover();
        float shown = 0f;
        for (int i = 0; i < 100; i++) {
            float next = cover.look(body, 0.016f, to -> true);
            assertTrue(next >= shown);
            shown = next;
        }
        assertEquals(1f, shown, 1e-3f);
        // one side is covered: four of five places stay free
        for (int i = 0; i < 200; i++) shown = cover.look(body, 0.016f, to -> to.z < 0.03f);
        assertEquals(0.8f, shown, 1e-2f);
        for (int i = 0; i < 200; i++) shown = cover.look(body, 0.016f, to -> false);
        assertEquals(0f, shown, 1e-3f);
    }

    @Test
    void aFrameHasItsHaloOnlyWhereTheSkyShowsTheSun() {
        var mc = mock(Minecraft.class);
        var options = mock(Options.class);
        when(options.getEffectiveRenderDistance()).thenReturn(12);
        setOptions(mc, options);
        mc.level = mock(ClientLevel.class);
        var hit = mock(BlockHitResult.class);
        when(hit.getType()).thenReturn(HitResult.Type.MISS);
        when(mc.level.clip(any(ClipContext.class))).thenReturn(hit);
        var projection = new Matrix4f().setPerspective(1.2f, 16f / 9f, 800f, 0.05f, true);
        try (var packs = mockStatic(ShaderPacks.class); var settings = mockStatic(TweaksSettings.class)) {
            settings.when(() -> TweaksSettings.get(SkyHalo.KEY, "true")).thenReturn("true");
            SkyHalo.reload();
            assertTrue(SkyHalo.on());
            var noon = sky(0f, HALF);
            // without the hook's projection there is nothing to place it with, and the bloom keeps the sun
            assertEquals(0, SkyHalo.frame(noon, mc).length);
            assertFalse(SkyHalo.replacesBloom());

            float[] values = settle(noon, mc, projection);
            assertTrue(SkyHalo.replacesBloom());
            assertEquals(SkyHalo.FLOATS, values.length);
            assertEquals(1f, values[3]);
            assertArrayEquals(new float[] {0f, 1f, 0f}, new float[] {values[12], values[13], values[14]}, 1e-5f);
            assertEquals(0.5f, values[16], 0.01f);
            assertEquals(0f, values[24]);

            float[] night = settle(sky(HALF, 0f), mc, projection);
            assertEquals(0f, night[16]);
            assertTrue(night[26] > night[24] && night[26] > 0.1f);
            assertTrue(night[26] < values[18] / 2f);

            // the sun in the direction the camera looks: in the middle of the picture
            var east = new Quaternionf().rotationYXZ(-QUARTER, 0f, 0f);
            float[] morning = settle(new HaloSky(-QUARTER, QUARTER, 1f, 1f, east, Vec3.ZERO), mc, projection);
            assertArrayEquals(new float[] {0f, 0f, -1f}, new float[] {morning[12], morning[13], morning[14]}, 1e-5f);

            SkyHalo.projection(projection);
            assertEquals(0, SkyHalo.frame(null, mc).length);
            SkyHalo.projection(projection);
            assertEquals(0, SkyHalo.frame(new HaloSky(0f, HALF, 0f, 1f, new Quaternionf(), Vec3.ZERO), mc).length);
            when(hit.getType()).thenReturn(HitResult.Type.BLOCK);
            assertEquals(0, settle(noon, mc, projection).length);
            when(hit.getType()).thenReturn(HitResult.Type.MISS);

            var player = mock(LocalPlayer.class);
            when(mc.getCameraEntity()).thenReturn(player);
            assertEquals(SkyHalo.FLOATS, settle(noon, mc, projection).length);
            for (var effect : List.of(MobEffects.BLINDNESS, MobEffects.DARKNESS)) {
                when(player.hasEffect(effect)).thenReturn(true);
                SkyHalo.projection(projection);
                assertEquals(0, SkyHalo.frame(noon, mc).length);
                when(player.hasEffect(effect)).thenReturn(false);
            }
            packs.when(ShaderPacks::inUse).thenReturn(true);
            SkyHalo.projection(projection);
            assertEquals(0, SkyHalo.frame(noon, mc).length);
            assertFalse(SkyHalo.wanted());
            packs.when(ShaderPacks::inUse).thenReturn(false);

            settings.when(() -> TweaksSettings.get(SkyHalo.KEY, "true")).thenReturn(" FALSE ");
            SkyHalo.reload();
            SkyHalo.projection(projection);
            assertEquals(0, SkyHalo.frame(noon, mc).length);
            assertFalse(SkyHalo.replacesBloom());
            settings.when(() -> TweaksSettings.get(SkyHalo.KEY, "true")).thenReturn("true");
            SkyHalo.reload();
        }
    }

    @Test
    void theShadersKnowTheSameValuesInTheSameOrder() throws Exception {
        var names = List.of("HaloRay", "HaloRayAcross", "HaloRayUp", "HaloSun", "HaloSunLight", "HaloMoon", "HaloMoonLight");
        assertEquals(SkyHalo.FLOATS, names.size() * 4);
        String newer = Files.readString(Path.of(
                "platform/renderpearl/resources/assets/presentation-tweaks/shaders/include/sky_halo.glsl")).replace("\r", "");
        String older = Files.readString(Path.of(
                "platform/blaze3d/resources/assets/presentation-tweaks/shaders/include/sky_halo.glsl")).replace("\r", "");
        assertEquals(newer, older);
        assertEquals(names, found("vec4 (Halo\\w+);", newer));
        String oldest = Files.readString(Path.of(
                "platform/mc1.21.1/resources/assets/minecraft/shaders/core/presentation_tweaks_fxaa.fsh")).replace("\r", "");
        assertEquals(names, found("uniform vec4 (Halo\\w+);", oldest));
        assertTrue(oldest.contains(newer.substring(newer.indexOf("// The squared length")).strip()));
        assertEquals(names, found("\"name\": \"(Halo\\w+)\"", Files.readString(Path.of(
                "platform/mc1.21.1/resources/assets/minecraft/shaders/core/presentation_tweaks_fxaa.json"))));
        for (String version : List.of("blaze3d", "mc26.3", "mc26.4")) {
            for (String chain : List.of("fxaa", "bloom_fxaa")) {
                String json = Files.readString(Path.of("platform", version,
                        "resources/assets/presentation-tweaks/post_effect", chain + ".json"));
                assertEquals(names, found("\"name\": \"(Halo\\w+)\"", json), version + " " + chain);
            }
        }
    }

    private static List<String> found(String pattern, String text) {
        var all = new ArrayList<String>();
        var matcher = Pattern.compile(pattern).matcher(text);
        while (matcher.find()) all.add(matcher.group(1));
        return all;
    }

    private static HaloSky sky(float sun, float moon) {
        return new HaloSky(sun, moon, 1f, 1f, new Quaternionf(), Vec3.ZERO);
    }

    /** Frames until the fade has settled; they take no time of their own, so the clock is waited for. */
    private static float[] settle(HaloSky sky, Minecraft mc, Matrix4f projection) {
        float[] values = {};
        for (int i = 0; i < 12; i++) {
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
            SkyHalo.projection(projection);
            values = SkyHalo.frame(sky, mc);
        }
        return values;
    }

    private static void setOptions(Minecraft mc, Options options) {
        try {
            var field = Minecraft.class.getDeclaredField("options");
            field.setAccessible(true);
            field.set(mc, options);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}
