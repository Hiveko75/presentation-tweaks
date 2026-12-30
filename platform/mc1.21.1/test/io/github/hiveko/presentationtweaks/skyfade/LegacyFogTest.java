package io.github.hiveko.presentationtweaks.skyfade;

import static io.github.hiveko.presentationtweaks.StaticCalls.assertCalls;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import io.github.hiveko.presentationtweaks.skyfade.compat.AtmosphereAirFog;
import io.github.hiveko.presentationtweaks.skyfade.config.SkyFadeConfig;
import net.minecraft.SharedConstants;
import net.minecraft.client.Camera;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.Tesselator;
import io.github.hiveko.presentationtweaks.Tweaks;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.LightTexture;
import io.github.hiveko.presentationtweaks.skyfade.mixin.LevelRendererMixin;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import io.github.hiveko.atmospheretweaks.AirFog;
import net.fabricmc.loader.api.FabricLoader;

import io.github.hiveko.presentationtweaks.fxaa.FxaaCompat;
import io.github.hiveko.presentationtweaks.light.ExplosionLightHook;
import io.github.hiveko.presentationtweaks.mixin.fxaa.FxaaGameRendererMixin;
import io.github.hiveko.presentationtweaks.mixin.light.ExplosionPacketMixin;
import io.github.hiveko.presentationtweaks.skyfade.mixin.FogRendererMixin;
import io.github.hiveko.presentationtweaks.skyfade.mixin.SkyRendererMixin;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.world.level.Explosion;

class LegacyFogTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void capturesTerrainFogAndUsesTheCurrentSunAngleOnlyInAWorld() throws Throwable {
        var owner = FogRendererMixin.class;
        var lookup = MethodHandles.privateLookupIn(owner, MethodHandles.lookup());
        var fog = lookup.findStatic(owner, "skyFade$fog", MethodType.methodType(void.class,
                Camera.class, float.class, ClientLevel.class, int.class, float.class, CallbackInfo.class));
        var distance = lookup.findStatic(owner, "skyFade$distances", MethodType.methodType(void.class,
                Camera.class, FogRenderer.FogMode.class, float.class, boolean.class, float.class, CallbackInfo.class));
        var draw = MethodHandles.privateLookupIn(SkyRendererMixin.class, MethodHandles.lookup())
                .findVirtual(SkyRendererMixin.class, "skyFade$horizon", MethodType.methodType(void.class,
                        Matrix4f.class, Matrix4f.class, float.class, Camera.class, boolean.class, Runnable.class,
                        CallbackInfo.class)).bindTo(new SkyRendererMixin() {});
        var mc = mock(Minecraft.class);
        var camera = mock(Camera.class);
        var world = mock(ClientLevel.class);
        var matrix = new Matrix4f();
        try (var sky = mockStatic(SkyExtras.class); var render = mockStatic(RenderSystem.class);
             var client = mockStatic(Minecraft.class)) {
            client.when(Minecraft::getInstance).thenReturn(mc);
            render.when(RenderSystem::getShaderFogStart).thenReturn(4f);
            render.when(RenderSystem::getShaderFogEnd).thenReturn(32f);
            distance.invoke(camera, FogRenderer.FogMode.FOG_SKY, 64f, false, 0f, null);
            draw.invoke(matrix, matrix, 0.5f, camera, false, null, null);
            sky.verifyNoInteractions();
            mc.level = world;
            when(world.getSunAngle(0.5f)).thenReturn(2f);
            fog.invoke(camera, 0f, world, 4, 0f, null);
            distance.invoke(camera, FogRenderer.FogMode.FOG_TERRAIN, 64f, false, 0f, null);
            draw.invoke(matrix, matrix, 0.5f, camera, false, null, null);
            assertCalls(sky, () -> SkyExtras.fog(camera, world, 0f, 0f, 0f));
            assertCalls(sky, () -> SkyExtras.gameFog(4f, 32f, 64f));
            assertCalls(sky, () -> SkyExtras.draw(matrix, matrix, 2f));
        }
    }

    @Test
    void ignoresSmallNonDestructiveAndCustomExplosions() throws Throwable {
        var owner = ExplosionPacketMixin.class;
        var hook = MethodHandles.privateLookupIn(owner, MethodHandles.lookup()).findVirtual(owner,
                "pt$explosionLight", MethodType.methodType(void.class, ClientboundExplodePacket.class,
                        CallbackInfo.class)).bindTo(new ExplosionPacketMixin() {});
        var packet = mock(ClientboundExplodePacket.class);
        var mc = mock(Minecraft.class);
        when(packet.getPower()).thenReturn(1f, 2f);
        when(packet.getBlockInteraction()).thenReturn(Explosion.BlockInteraction.KEEP, Explosion.BlockInteraction.DESTROY);
        when(packet.getLargeExplosionParticles()).thenReturn(ParticleTypes.FLAME, ParticleTypes.EXPLOSION_EMITTER);
        when(packet.getY()).thenReturn(64d);
        try (var light = mockStatic(ExplosionLightHook.class); var client = mockStatic(Minecraft.class)) {
            client.when(Minecraft::getInstance).thenReturn(mc);
            for (int i = 0; i < 3; i++) hook.invoke(packet, null);
            light.verifyNoInteractions();
            hook.invoke(packet, null);
            assertCalls(light, () -> ExplosionLightHook.explosion(null, 0d, 64d, 0d));
        }
    }

    @Test
    void trimsAndNameTagsFollowIndependentPreferences() throws Throwable {
        var armor = io.github.hiveko.presentationtweaks.mixin.trims.GlowingTrimsMixin.class;
        var names = io.github.hiveko.presentationtweaks.mixin.nametags.NameTagBackgroundMixin.class;
        var trim = MethodHandles.privateLookupIn(armor, MethodHandles.lookup()).findVirtual(armor,
                "presentationTweaks$trimLight", MethodType.methodType(int.class, int.class)).bindTo(mock(armor));
        var opacity = MethodHandles.privateLookupIn(names, MethodHandles.lookup()).findVirtual(names,
                "presentationTweaks$noBackground", MethodType.methodType(float.class, Options.class, float.class,
                        com.llamalad7.mixinextras.injector.wrapoperation.Operation.class)).bindTo(mock(names));
        com.llamalad7.mixinextras.injector.wrapoperation.Operation<Float> original = args -> (Float) args[1];
        try (var settings = mockStatic(Tweaks.class)) {
            assertEquals(11, (int) trim.invoke(11));
            assertEquals(0.25f, (float) opacity.invoke(null, 0.25f, original));
            settings.when(Tweaks::glowingTrims).thenReturn(true);
            assertEquals(Tweaks.FULL_BRIGHT, (int) trim.invoke(11));
            assertEquals(0.25f, (float) opacity.invoke(null, 0.25f, original));
            settings.when(Tweaks::cleanNameTags).thenReturn(true);
            assertEquals(0f, (float) opacity.invoke(null, 0.25f, original));
        }
    }

    @Test
    void forwardsEachStageOfTheLegacyFrame() throws Throwable {
        var owner = FxaaGameRendererMixin.class;
        var renderer = new FxaaGameRendererMixin() {};
        var lookup = MethodHandles.privateLookupIn(owner, MethodHandles.lookup());
        var signature = MethodType.methodType(void.class, CallbackInfo.class);
        try (var effects = mockStatic(FxaaCompat.class)) {
            for (var stage : new String[]{"beginFrame", "worldDrawn", "fxaa", "releaseOnClose"}) {
                lookup.findVirtual(owner, "presentationTweaks$" + stage, signature).invoke(renderer, null);
            }
            assertCalls(effects, FxaaCompat::beginFrame);
            assertCalls(effects, FxaaCompat::worldDrawn);
            assertCalls(effects, FxaaCompat::afterWorld);
            assertCalls(effects, FxaaCompat::close);
        }
    }

    @Test
    void drawsBothLayersOnlyWhenEnabledAndRestoresCulling() {
        var camera = mock(Camera.class);
        var level = mock(ClientLevel.class);
        var matrix = new Matrix4f();
        when(camera.getPosition()).thenReturn(Vec3.ZERO);
        try (var sky = mockStatic(SkyFade.class); var settings = mockStatic(Tweaks.class);
             var config = mockStatic(SkyFadeConfig.class); var render = mockStatic(RenderSystem.class);
             var renderer = mockStatic(GameRenderer.class); var vertices = mockStatic(VertexBuffer.class);
             var tesselator = mockStatic(Tesselator.class, RETURNS_DEEP_STUBS);
             var buffers = mockConstruction(VertexBuffer.class)) {
            SkyExtras.fog(null, level, 0, 0, 0);
            SkyExtras.fog(camera, null, 0, 0, 0);
            SkyExtras.draw(matrix, matrix, 0);
            settings.when(Tweaks::skyFade).thenReturn(true);
            sky.when(SkyFade::shaderPack).thenReturn(true, false);
            SkyExtras.draw(matrix, matrix, 0);
            SkyExtras.draw(matrix, matrix, 0);
            config.when(SkyFadeConfig::horizonCover).thenReturn(true);
            sky.when(SkyFade::atmospherics).thenReturn(true, true, false);
            SkyExtras.draw(matrix, matrix, 0);
            assertTrue(buffers.constructed().isEmpty());
            sky.when(SkyFade::active).thenReturn(true);
            when(camera.getFluidInCamera()).thenReturn(FogType.WATER, FogType.NONE);
            when(level.getMinBuildHeight()).thenReturn(-64, 1, -64);
            for (int i = 0; i < 3; i++) {
                SkyExtras.fog(camera, level, 0, 1, 0);
                SkyExtras.draw(matrix, matrix, 0);
            }
            assertEquals(2, buffers.constructed().size());
            for (var buffer : buffers.constructed()) {
                verify(buffer).upload(any());
                verify(buffer, times(3)).drawWithShader(any(), same(matrix), isNull());
            }
            assertCalls(render, RenderSystem::enableCull, times(3));
            var band = buffers.constructed().getFirst();
            doThrow(new IllegalStateException("driver")).when(band).drawWithShader(any(), same(matrix), isNull());
            SkyExtras.draw(matrix, matrix, 0);
            SkyExtras.draw(matrix, matrix, 0);
            verify(band, times(4)).drawWithShader(any(), same(matrix), isNull());
            assertCalls(render, RenderSystem::enableCull, times(4));
            assertEquals(new Matrix4f(), matrix);
        }
    }

    @Test
    void restoresTheGameCloudTargetWhenTheEarlyPassThrows() throws Throwable {
        var owner = LevelRendererMixin.class;
        var renderer = mock(owner);
        var lookup = MethodHandles.privateLookupIn(owner, MethodHandles.lookup());
        var copy = lookup.findVirtual(owner, "skyFade$copySky", MethodType.methodType(void.class, CallbackInfo.class));
        var fog = lookup.findVirtual(owner, "skyFade$terrainFogSet", MethodType.methodType(void.class,
                DeltaTracker.class, boolean.class, Camera.class, GameRenderer.class, LightTexture.class,
                Matrix4f.class, Matrix4f.class, CallbackInfo.class)).bindTo(renderer);
        var frame = lookup.findVarHandle(owner, "cloudsTarget", RenderTarget.class);
        var main = mock(RenderTarget.class);
        main.width = 800;
        main.height = 600;
        main.frameBufferId = 12;
        var original = mock(RenderTarget.class);
        var early = mock(RenderTarget.class);
        frame.set(renderer, original);
        var camera = mock(Camera.class);
        when(camera.getPosition()).thenReturn(Vec3.ZERO);
        var timing = mock(DeltaTracker.class);
        var mc = mock(Minecraft.class);
        var options = mock(Options.class);
        var setting = Minecraft.class.getDeclaredField("options");
        setting.setAccessible(true);
        setting.set(mc, options);
        when(mc.getMainRenderTarget()).thenReturn(main);
        when(options.getCloudsType()).thenReturn(CloudStatus.OFF, CloudStatus.FANCY);
        try (var client = mockStatic(Minecraft.class); var cloud = mockStatic(CloudTexture.class);
             var sky = mockStatic(SkyFade.class); var gl = mockStatic(SkyGl.class); var extras = mockStatic(SkyExtras.class)) {
            client.when(Minecraft::getInstance).thenReturn(mc);
            copy.invoke(renderer, null);
            gl.verifyNoInteractions();
            sky.when(SkyFade::active).thenReturn(true);
            copy.invoke(renderer, null);
            assertCalls(gl, () -> SkyGl.copyFromFramebuffer(12, 800, 600));
            fog.invoke(timing, false, camera, null, null, null, null, null);
            cloud.when(() -> CloudTexture.draw(eq(main), any())).thenAnswer(call -> {
                java.util.function.Consumer<RenderTarget> draw = call.getArgument(1);
                draw.accept(early);
                return null;
            });
            var failure = new IllegalStateException("pack failed");
            doAnswer(call -> {
                assertSame(early, frame.get(renderer));
                throw failure;
            }).when(renderer).renderClouds(any(), any(), any(), anyFloat(), anyDouble(), anyDouble(), anyDouble());
            var error = assertThrows(IllegalStateException.class, () -> {
                fog.invoke(timing, false, camera, null, null, null, null, null);
            });
            assertSame(failure, error);
            assertSame(original, frame.get(renderer));
            lookup.findVirtual(owner, "skyFade$cloudsDrawn", MethodType.methodType(void.class, CallbackInfo.class))
                    .invoke(renderer, null);
            assertCalls(cloud, CloudTexture::gameDrew);
        }
    }

    @Test
    void followsLiveAtmosphereSettingsAfterLookingUpTheFieldsOnce() throws ReflectiveOperationException {
        var loader = mock(FabricLoader.class);
        when(loader.isModLoaded("atmosphere-tweaks")).thenReturn(true);
        try (var fabric = mockStatic(FabricLoader.class)) {
            fabric.when(FabricLoader::getInstance).thenReturn(loader);
            assertNull(AtmosphereAirFog.distances());
            AirFog.set(true, 8, 12);
            assertEquals(new FogRange(8, 12), AtmosphereAirFog.distances());
            AirFog.set(true, 8, 18);
            assertEquals(new FogRange(8, 18), AtmosphereAirFog.distances());
            AirFog.set(false, 8, 18);
            assertNull(AtmosphereAirFog.distances());
            verify(loader).isModLoaded("atmosphere-tweaks");
            var owner = AtmosphereAirFog.class;
            var lookup = MethodHandles.privateLookupIn(owner, MethodHandles.lookup());
            var master = lookup.findStaticVarHandle(owner, "on", java.lang.reflect.Field.class);
            master.set(AirFog.class.getDeclaredField("from"));
            assertNull(AtmosphereAirFog.distances());
            assertNull(AtmosphereAirFog.distances());
            lookup.findStaticVarHandle(owner, "looked", boolean.class).set(false);
            when(loader.isModLoaded("atmosphere-tweaks")).thenReturn(false);
            assertNull(AtmosphereAirFog.distances());
            verify(loader, times(2)).isModLoaded("atmosphere-tweaks");
        }
    }

    @Test
    void distantTerrainUsesTheCloserValidRangeButNotRenderDistanceFog() {
        assertTrue(SkyExtras.edgeFog(95, 100, 100));
        assertFalse(SkyExtras.edgeFog(20, 100, 100));
        assertFalse(SkyExtras.edgeFog(75, 80, 100));
        try (var config = mockStatic(SkyFadeConfig.class);
             var render = mockStatic(RenderSystem.class);
             var air = mockStatic(AtmosphereAirFog.class)) {
            SkyExtras.terrainFog();
            assertNull(SkyExtras.dhBiomeFog());
            config.when(SkyFadeConfig::dhBiomeFog).thenReturn(true);
            render.when(RenderSystem::getShaderFogStart).thenReturn(1e10f);
            SkyExtras.gameFog(95, 100, 100);
            SkyExtras.terrainFog();
            assertNull(SkyExtras.dhBiomeFog());
            for (FogRange range : new FogRange[] {new FogRange(10, 5), new FogRange(20, 60), new FogRange(2, 12)}) {
                air.when(AtmosphereAirFog::distances).thenReturn(range);
                SkyExtras.gameFog(4, 20, 100);
                SkyExtras.terrainFog();
                assertEquals(range.start() == 2 ? range : new FogRange(4, 20), SkyExtras.dhBiomeFog());
            }
            SkyExtras.gameFog(0, 1e10f, 100);
            SkyExtras.terrainFog();
            assertEquals(new FogRange(2, 12), SkyExtras.dhBiomeFog());
            SkyExtras.terrainFog();
            assertNull(SkyExtras.dhBiomeFog());
        }
    }

    @Test
    void earlyCloudFramesReuseTargetsAndStopAfterFailure() {
        var main = mock(RenderTarget.class);
        try (var sky = mockStatic(SkyFade.class);
             var config = mockStatic(SkyFadeConfig.class);
             var render = mockStatic(RenderSystem.class);
             var targets = mockConstruction(TextureTarget.class, (target, call) -> {
                 target.width = (int) call.arguments().get(0);
                 target.height = (int) call.arguments().get(1);
                 when(target.getColorTextureId()).thenReturn(17);
                 when(target.getDepthTextureId()).thenReturn(23);
             })) {
            sky.when(SkyFade::skyReady).thenReturn(true);
            config.when(SkyFadeConfig::cloudsSmoothActive).thenReturn(true);
            render.when(RenderSystem::getShaderFogColor).thenReturn(new float[] {1, 1, 1, 1});
            CloudTexture.newFrame();
            CloudTexture.draw(null, t -> fail());
            CloudTexture.draw(main, t -> fail());
            CloudTexture.gameDrew();
            CloudTexture.draw(main, t -> fail());
            assertEquals(0, CloudTexture.colorId());
            main.width = 200;
            main.height = 100;
            CloudTexture.gameDrew();
            CloudTexture.draw(main, t -> assertSame(targets.constructed().getFirst(), t));
            assertEquals(17, CloudTexture.colorId());
            assertEquals(23, CloudTexture.depthId());
            CloudTexture.newFrame();
            assertEquals(0, CloudTexture.depthId());
            CloudTexture.gameDrew();
            CloudTexture.draw(main, t -> assertEquals(1, targets.constructed().size()));
            main.height++;
            CloudTexture.gameDrew();
            CloudTexture.draw(main, t -> { throw new IllegalStateException("simulated failure"); });
            verify(targets.constructed().getFirst()).destroyBuffers();
            assertEquals(0, CloudTexture.colorId());
            CloudTexture.draw(main, t -> fail());
        }
    }
}
