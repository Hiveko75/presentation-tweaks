package io.github.hiveko.presentationtweaks.bloom;

import static io.github.hiveko.presentationtweaks.StaticCalls.assertCalls;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import io.github.hiveko.presentationtweaks.mixin.bloom.BloomItemDrawMixin;
import io.github.hiveko.presentationtweaks.mixin.bloom.BloomSkyMixin;
import io.github.hiveko.presentationtweaks.mixin.bloom.BloomParticleDrawMixin;
import net.minecraft.client.particle.SingleQuadParticle;
import io.github.hiveko.presentationtweaks.mixin.bloom.BloomTerrainPipelineMixin;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import org.junit.jupiter.api.Test;

class DrawHookTest {
    // Parameter types differ between 26.3 and 26.4.
    private static MethodHandle hook(Class<?> owner, String name) throws ReflectiveOperationException {
        var method = Arrays.stream(owner.getDeclaredMethods()).filter(m -> m.getName().equals(name))
                .findFirst().orElseThrow();
        return MethodHandles.privateLookupIn(owner, MethodHandles.lookup()).unreflect(method);
    }

    @Test
    void checksEachMarkBeforeDrawingButNeverSkipsOrdinaryGeometry() throws Throwable {
        var guard = hook(BloomItemDrawMixin.class, "pt$guard").bindTo(new BloomItemDrawMixin() {});
        var pass = mock(RenderPass.class, RETURNS_DEEP_STUBS);
        var plain = mock(BloomSkyPipeline.class);
        var item = mock(BloomItemPipeline.class);
        var creature = mock(BloomCreaturePipeline.class);
        var drawn = new ArrayList<Object>();
        Operation<Void> draw = args -> {
            drawn.add(args[2]);
            return null;
        };
        var loader = mock(FabricLoader.class);
        try (var fabric = mockStatic(FabricLoader.class)) {
            fabric.when(FabricLoader::getInstance).thenReturn(loader);
            try (var render = mockStatic(RenderSystem.class); var items = mockStatic(BloomItemGlow.class);
                 var mobs = mockStatic(BloomCreatureGlow.class)) {
                guard.invoke(null, pass, plain, draw);
                guard.invoke(null, pass, item, draw);
                guard.invoke(null, pass, creature, draw);
                assertCalls(items, () -> BloomItemGlow.failed(any(IllegalStateException.class)));
                assertCalls(mobs, () -> BloomCreatureGlow.failed(any(IllegalStateException.class)));
                assertEquals(List.of(plain), drawn);
                items.when(BloomItemGlow::failure).thenReturn(true, false);
                mobs.when(BloomCreatureGlow::failure).thenReturn(true, false);
                guard.invoke(null, pass, item, draw);
                guard.invoke(null, pass, creature, draw);
                assertEquals(List.of(plain), drawn);
                try (var setup = mockStatic(MarkSetup.class, invocation -> true)) {
                    guard.invoke(null, pass, item, draw);
                    guard.invoke(null, pass, creature, draw);
                    assertEquals(List.of(plain, item, creature), drawn);
                }
            }
        }
    }

    @Test
    void glowLayerNeedsBothAnExpectedFrameAndTheRightParticleKind() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var layer = SingleQuadParticle.Layer.TRANSLUCENT;
        var particle = new Object();
        try (var particles = mockStatic(BloomParticles.class)) {
            assertNull(BloomParticleLayer.select(null, particle));
            assertSame(layer, BloomParticleLayer.select(layer, particle));
            particles.when(BloomParticles::expected).thenReturn(true);
            assertSame(layer, BloomParticleLayer.select(layer, particle));
            particles.when(() -> BloomParticles.glowKind(particle)).thenReturn(true);
            assertSame(BloomParticleLayer.GLOW, BloomParticleLayer.select(layer, particle));
            assertNotSame(layer, BloomParticleLayer.GLOW);
        }
    }

    @Test
    void particleFailureRetriesWithTheUnderlyingPipeline() throws Throwable {
        var guard = hook(BloomParticleDrawMixin.class, "pt$guard");
        var base = mock(BloomItemPipeline.class);
        var glow = mock(BloomParticlePipeline.class);
        when(glow.base()).thenReturn(base);
        var original = mock(CompiledRenderPipeline.class);
        var failure = new IllegalStateException("particles rejected");
        var calls = new ArrayList<Object>();
        Operation<CompiledRenderPipeline> resolve = args -> {
            calls.add(args[0]);
            if (args[0] == glow) throw failure;
            return original;
        };
        Object[] args = guard.type().parameterCount() == 2 ? new Object[]{glow, resolve}
                : new Object[]{glow, null, resolve};
        try (var particles = mockStatic(BloomParticles.class)) {
            assertSame(original, guard.invokeWithArguments(args));
            assertCalls(particles, () -> BloomParticles.failed(failure));
            args[0] = base;
            assertSame(original, guard.invokeWithArguments(args));
            assertEquals(List.of(glow, base, base), calls);
        }
    }

    @Test
    void terrainRestoresTheOriginalWhenTheOptionalPipelineCannotCompile() throws Throwable {
        var compile = hook(BloomTerrainPipelineMixin.class, "pt$compile")
                .bindTo(mock(BloomTerrainPipelineMixin.class));
        var base = mock(BloomItemPipeline.class);
        var variant = mock(BloomTerrainPipeline.class);
        var failure = new IllegalStateException("terrain rejected");
        var original = mock(CompiledRenderPipeline.class);
        var marked = mock(CompiledRenderPipeline.class);
        var reject = new java.util.concurrent.atomic.AtomicBoolean();
        Operation<CompiledRenderPipeline> resolve = args -> {
            if (args[0] == base) return original;
            assertSame(variant, args[0]);
            if (reject.get()) throw failure;
            return marked;
        };
        Object[] args = compile.type().parameterCount() == 2 ? new Object[]{base, resolve}
                : new Object[]{base, null, resolve};
        try (var pass = mockStatic(BloomPass.class); var terrain = mockStatic(BloomTerrainPipeline.class)) {
            terrain.when(() -> BloomTerrainPipeline.select(base)).thenReturn(base, variant);
            assertSame(original, compile.invokeWithArguments(args));
            assertSame(marked, compile.invokeWithArguments(args));
            reject.set(true);
            assertSame(original, compile.invokeWithArguments(args));
            assertCalls(pass, () -> BloomPass.terrainFailed(failure));
        }
    }

    @Test
    void skyCompilationFailureFallsBackOnceAndConsumesTheMark() throws Throwable {
        var hook = hook(BloomSkyMixin.class, "pt$mark").bindTo(new BloomSkyMixin() {});
        var base = mock(BloomItemPipeline.class);
        var variant = mock(BloomSkyPipeline.class);
        var compiled = mock(CompiledRenderPipeline.class);
        var calls = new ArrayList<Object>();
        var failure = new IllegalStateException("variant rejected");
        Operation<CompiledRenderPipeline> compile = args -> {
            calls.add(args[0]);
            if (args[0] == variant) throw failure;
            return compiled;
        };
        Object[] args = hook.type().parameterCount() == 2 ? new Object[]{base, compile}
                : new Object[]{base, null, compile};
        try (var pass = mockStatic(BloomPass.class); var sky = mockStatic(BloomSkyPipeline.class, call -> variant)) {
            CelestialMark.SUN.start();
            assertSame(compiled, hook.invokeWithArguments(args));
            assertSame(compiled, hook.invokeWithArguments(args));
            assertCalls(pass, () -> BloomPass.skyFailed(failure));
            assertEquals(List.of(variant, base, base), calls);
        }
    }
}
