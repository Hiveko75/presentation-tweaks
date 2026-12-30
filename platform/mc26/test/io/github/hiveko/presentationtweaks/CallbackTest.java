package io.github.hiveko.presentationtweaks;

import static io.github.hiveko.presentationtweaks.StaticCalls.assertCalls;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.systems.RenderSystem;
import io.github.hiveko.presentationtweaks.fire.TightFire;
import io.github.hiveko.presentationtweaks.fxaa.FxaaCompat;
import io.github.hiveko.presentationtweaks.light.ExplosionLightHook;
import io.github.hiveko.presentationtweaks.mixin.fire.FabricFireOffsetMixin;
import io.github.hiveko.presentationtweaks.mixin.fire.FireOffsetMixin;
import io.github.hiveko.presentationtweaks.mixin.fxaa.FxaaGameRendererMixin;
import io.github.hiveko.presentationtweaks.mixin.fxaa.FxaaGuiRendererMixin;
import io.github.hiveko.presentationtweaks.mixin.light.ExplosionPacketMixin;
import io.github.hiveko.presentationtweaks.mixin.nametags.NameTagBackgroundMixin;
import io.github.hiveko.presentationtweaks.mixin.trims.GlowingTrimsMixin;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

class CallbackTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static MethodHandle callback(Class<?> owner, Object instance, String name) throws ReflectiveOperationException {
        var method = Arrays.stream(owner.getDeclaredMethods()).filter(m -> m.getName().endsWith("$" + name))
                .findFirst().orElseThrow();
        return MethodHandles.privateLookupIn(owner, MethodHandles.lookup()).unreflect(method).bindTo(instance);
    }

    @Test
    void otherEntitiesStillEmitParticlesWithTheLocalFilterEnabled() throws Throwable {
        var owner = io.github.hiveko.presentationtweaks.mixin.particles.OwnEffectParticlesMixin.class;
        var filter = callback(owner, mock(owner), "hideOwn");
        var level = mock(net.minecraft.world.level.Level.class);
        var mc = mock(Minecraft.class);
        var calls = new java.util.concurrent.atomic.AtomicInteger();
        Operation<Void> emit = args -> {
            assertSame(level, args[0]);
            assertSame(ParticleTypes.FLAME, args[1]);
            assertEquals(6d, args[7]);
            calls.incrementAndGet();
            return null;
        };
        var loader = mock(FabricLoader.class);
        try (var fabric = mockStatic(FabricLoader.class); var client = mockStatic(Minecraft.class)) {
            fabric.when(FabricLoader::getInstance).thenReturn(loader);
            client.when(Minecraft::getInstance).thenReturn(mc);
            try (var settings = mockStatic(Tweaks.class)) {
                settings.when(Tweaks::hideOwnEffectParticles).thenReturn(false, true);
                when(level.isClientSide()).thenReturn(false, true);
                for (int i = 0; i < 4; i++) {
                    if (i == 3) mc.player = mock(net.minecraft.client.player.LocalPlayer.class);
                    filter.invoke(level, ParticleTypes.FLAME, 1d, 2d, 3d, 4d, 5d, 6d, emit);
                }
                assertEquals(4, calls.get());
            }
        }
    }

    @Test
    void fogAndLastStepHooksCanOnlyTurnAnExistingOptionOff() throws Throwable {
        var owner = io.github.hiveko.presentationtweaks.skyfade.mixin.FogOcclusionMixin.class;
        var fog = callback(owner, mock(owner), "useFogOcclusion");
        var type = io.github.hiveko.presentationtweaks.mixin.fxaa.CbbgLastStepMixin.class;
        var check = MethodHandles.privateLookupIn(type, MethodHandles.lookup()).findStatic(type,
                "presentationTweaks$nothingLeftToRound", java.lang.invoke.MethodType.methodType(void.class,
                        org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable.class));
        var result = new org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean>("isEnabled", true, true);
        try (var sky = mockStatic(io.github.hiveko.presentationtweaks.skyfade.SkyFade.class);
             var render = mockStatic(RenderSystem.class);
             var rounding = mockStatic(io.github.hiveko.presentationtweaks.fxaa.CbbgLastStep.class)) {
            assertFalse((boolean) fog.invoke(false));
            assertTrue((boolean) fog.invoke(true));
            sky.when(io.github.hiveko.presentationtweaks.skyfade.SkyFade::suppressFogOcclusion).thenReturn(true);
            assertFalse((boolean) fog.invoke(true));
            check.invoke(result);
            assertFalse(result.isCancelled());
            rounding.verifyNoInteractions();
            render.when(RenderSystem::isOnRenderThread).thenReturn(true);
            check.invoke(result);
            assertFalse(result.isCancelled());
            rounding.when(io.github.hiveko.presentationtweaks.fxaa.CbbgLastStep::unnecessary).thenReturn(true);
            check.invoke(result);
            assertTrue(result.isCancelled());
            assertFalse(result.getReturnValue());
        }
    }

    @Test
    void trimAndNameTagSettingsAreIndependent() throws Throwable {
        var trim = callback(GlowingTrimsMixin.class, mock(GlowingTrimsMixin.class), "trimLight");
        var background = callback(NameTagBackgroundMixin.class, mock(NameTagBackgroundMixin.class), "noBackground");
        Operation<Float> original = args -> ((Float) args[1]) / 2;
        var loader = mock(FabricLoader.class);
        try (var fabric = mockStatic(FabricLoader.class)) {
            fabric.when(FabricLoader::getInstance).thenReturn(loader);
            try (var options = mockStatic(Tweaks.class)) {
                assertEquals(11, (int) trim.invoke(11));
                assertEquals(0.25f, (float) background.invoke(null, 0.5f, original));
                options.when(Tweaks::glowingTrims).thenReturn(true);
                assertEquals(Tweaks.FULL_BRIGHT, (int) trim.invoke(11));
                assertEquals(0.25f, (float) background.invoke(null, 0.5f, original));
                options.when(Tweaks::cleanNameTags).thenReturn(true);
                assertEquals(0f, (float) background.invoke(null, 0.5f, original));
            }
        }
    }

    @Test
    void vanillaAndFabricRenderersForwardOnlyEligibleFireToTheOffsetHook() throws Throwable {
        var loader = mock(FabricLoader.class);
        try (var fabric = mockStatic(FabricLoader.class)) {
            fabric.when(FabricLoader::getInstance).thenReturn(loader);
            try (var fire = mockStatic(TightFire.class)) {
                var state = Blocks.FIRE.defaultBlockState();
                var pos = BlockPos.ZERO;
                var shifted = new Vec3(0, -0.5, 0);
                Operation<Vec3> original = args -> Vec3.ZERO;
                for (Class<?> owner : List.of(FireOffsetMixin.class, FabricFireOffsetMixin.class)) {
                    var renderer = mock(owner);
                    var draw = callback(owner, renderer, "fireOffset");
                    boolean retained = draw.type().parameterCount() == 3;
                    var note = retained ? callback(owner, renderer, "noteLevel") : null;
                    Class<?> levelType = retained ? note.type().parameterType(1) : draw.type().parameterType(3);
                    Object world = mock(levelType);
                    Object[] args = retained ? new Object[]{state, pos, original} : new Object[]{state, pos, original, world};
                    if (retained) note.invoke(null, world);
                    fire.when(() -> TightFire.shifts(state)).thenReturn(false, true);
                    fire.when(() -> TightFire.offsetFromRenderer(eq(state), any(), eq(pos))).thenReturn(shifted);
                    assertSame(Vec3.ZERO, draw.invokeWithArguments(args));
                    assertSame(shifted, draw.invokeWithArguments(args));
                    if (retained) {
                        callback(owner, renderer, "forgetLevel").invoke((CallbackInfo) null);
                        assertSame(Vec3.ZERO, draw.invokeWithArguments(args));
                    }
                }
            }
        }
    }

    @Test
    void sodiumUsesOnlyTheRenderersSnapshotAndKeepsTheOriginalWhenItCannotRead() throws Throwable {
        var owner = io.github.hiveko.presentationtweaks.mixin.fire.SodiumFireOffsetMixin.class;
        var renderer = mock(owner);
        var draw = callback(owner, renderer, "fireOffset");
        var outline = io.github.hiveko.presentationtweaks.mixin.fire.FireOutlineMixin.class;
        var move = callback(outline, mock(outline), "moveFireOutline");
        var world = mock(net.minecraft.world.level.BlockGetter.class);
        var state = Blocks.FIRE.defaultBlockState();
        var loader = mock(FabricLoader.class);
        var pos = BlockPos.ZERO;
        var shifted = new Vec3(0, -0.5, 0);
        var original = new Vec3(1, 0, 0);
        Operation<Vec3> vanilla = args -> original;
        try (var fabric = mockStatic(FabricLoader.class)) {
            fabric.when(FabricLoader::getInstance).thenReturn(loader);
            try (var fire = mockStatic(TightFire.class);
                 var worlds = mockStatic(io.github.hiveko.presentationtweaks.fire.RendererWorld.class)) {
                assertSame(original, draw.invoke(state, pos, vanilla));
                worlds.verifyNoInteractions();
                fire.when(() -> TightFire.shifts(state)).thenReturn(true);
                assertSame(Vec3.ZERO, draw.invoke(state, pos, vanilla));
                worlds.when(() -> io.github.hiveko.presentationtweaks.fire.RendererWorld.of(renderer)).thenReturn(world);
                fire.when(() -> TightFire.offset(state, world, pos)).thenReturn(shifted)
                        .thenThrow(new IllegalStateException("chunk unavailable"));
                assertSame(shifted, draw.invoke(state, pos, vanilla));
                assertSame(Vec3.ZERO, draw.invoke(state, pos, vanilla));
                assertCalls(fire, TightFire::chunkBuilderAnswered, times(2));
                var shape = net.minecraft.world.phys.shapes.Shapes.block();
                var moved = shape.move(0, -0.5, 0);
                Operation<net.minecraft.world.phys.shapes.VoxelShape> block = args -> shape;
                fire.when(() -> TightFire.outline(shape, state, world, pos)).thenReturn(moved);
                assertSame(moved, move.invoke(state, world, pos, null, block));
            }
        }
    }

    @Test
    void ticksLightSourcesAndTracksTheExactReloadFuture() throws Throwable {
        var lights = io.github.hiveko.presentationtweaks.mixin.light.ExplosionTickMixin.class;
        var level = mock(lights);
        try (var hook = mockStatic(ExplosionLightHook.class)) {
            callback(lights, level, "explosionLights").invoke(null, null);
            assertCalls(hook, () -> ExplosionLightHook.tick(level));
        }
        var owner = Class.forName("io.github.hiveko.presentationtweaks.skyfade.mixin.HorizonReloadMixin");
        var future = new java.util.concurrent.CompletableFuture<Void>();
        var result = new org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<>(
                "reloadResourcePacks", false, future);
        try (var reload = mockStatic(io.github.hiveko.presentationtweaks.skyfade.config.HorizonReload.class)) {
            callback(owner, mock(owner), "reloadRequested").invoke(result);
            assertCalls(reload, () -> io.github.hiveko.presentationtweaks.skyfade.config.HorizonReload.requested(future));
        }
    }

    @Test
    void onlyLargeExplosionParticlesForwardTheirCenter() throws Throwable {
        var packet = mock(ClientboundExplodePacket.class);
        var client = mock(Minecraft.class);
        var receive = callback(ExplosionPacketMixin.class, mock(ExplosionPacketMixin.class), "explosionLight");
        var point = new Vec3(1, -2, 3);
        when(packet.center()).thenReturn(point);
        boolean optional = ClientboundExplodePacket.class.getMethod("explosionParticle").getReturnType() == Optional.class;
        Object small = optional ? Optional.of(ParticleTypes.EXPLOSION) : ParticleTypes.EXPLOSION;
        Object large = optional ? Optional.of(ParticleTypes.EXPLOSION_EMITTER) : ParticleTypes.EXPLOSION_EMITTER;
        doReturn(small, large).when(packet).explosionParticle();
        try (var light = mockStatic(ExplosionLightHook.class); var game = mockStatic(Minecraft.class)) {
            game.when(Minecraft::getInstance).thenReturn(client);
            receive.invoke(packet, null);
            light.verifyNoInteractions();
            receive.invoke(packet, null);
            assertCalls(light, () -> ExplosionLightHook.explosion(null, 1, -2, 3));
        }
    }

    @Test
    void cancelsOnlyTheVignetteAlreadyDrawnByFxaa() throws Throwable {
        var renderer = mock(FxaaGameRendererMixin.class);
        var gui = mock(FxaaGuiRendererMixin.class);
        var draw = callback(FxaaGuiRendererMixin.class, gui, "vignetteAlreadyApplied");
        var event = new CallbackInfo("draw", true);
        try (var effect = mockStatic(FxaaCompat.class)) {
            callback(FxaaGameRendererMixin.class, renderer, "giveBackMainPicture").invoke(event);
            assertCalls(effect, FxaaCompat::beginFrame);
            draw.invoke(null, event);
            assertFalse(event.isCancelled());
            effect.when(() -> FxaaCompat.tookVignette(null)).thenReturn(true);
            draw.invoke(null, event);
            assertTrue(event.isCancelled());
            callback(FxaaGameRendererMixin.class, renderer, "frameFinished").invoke(event);
            callback(FxaaGameRendererMixin.class, renderer, "releaseOnClose").invoke(event);
            assertCalls(effect, FxaaCompat::endFrame);
            assertCalls(effect, FxaaCompat::close);
        }
    }
}
