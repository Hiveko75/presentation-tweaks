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
import io.github.hiveko.presentationtweaks.mixin.bloom.BloomWorldFrameMixin;
import io.github.hiveko.presentationtweaks.mixin.bloom.BloomDepthMixin;
import io.github.hiveko.presentationtweaks.mixin.bloom.BloomMarkTypeMixin;
import io.github.hiveko.presentationtweaks.mixin.bloom.BloomCreatureStateMixin;
import io.github.hiveko.presentationtweaks.mixin.bloom.BloomItemResolverMixin;
import io.github.hiveko.presentationtweaks.mixin.bloom.BloomItemLayerMixin;
import io.github.hiveko.presentationtweaks.mixin.bloom.BloomItemSubmitMixin;
import io.github.hiveko.presentationtweaks.mixin.bloom.BloomExplosionMixin;
import io.github.hiveko.presentationtweaks.mixin.bloom.BloomParticleTagMixin;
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
    void shaderReloadOnlyPublishesTheInstalledCandidate() throws Throwable {
        var before = io.github.hiveko.presentationtweaks.mixin.bloom.BloomShaderActiveMixin.class;
        var after = io.github.hiveko.presentationtweaks.mixin.bloom.BloomShaderInstalledMixin.class;
        var candidate = hook(before, "pt$candidate").bindTo(mock(before));
        var install = hook(after, "pt$installed").bindTo(mock(after));
        var configType = candidate.type().parameterType(1);
        var first = mock(configType);
        var next = mock(configType);
        BloomShaderGate.result(first, BloomShaderGate.ITEM_VERTEX, true);
        candidate.invoke(null, first, null);
        install.invoke(null);
        assertTrue(BloomShaderGate.itemVertex());
        candidate.invoke(null, next, null);
        assertTrue(BloomShaderGate.itemVertex());
        install.invoke(null);
        assertFalse(BloomShaderGate.itemVertex());
    }

    @Test
    void leavesResourcePackRecoveryEnabledForEveryOtherChain() throws Throwable {
        var owner = io.github.hiveko.presentationtweaks.mixin.fxaa.FxaaShaderRecoveryMixin.class;
        var recover = hook(owner, "presentationTweaks$keepResourcePacks").bindTo(mock(owner));
        var error = new IllegalStateException("unknown chain");
        for (String id : List.of("fxaa", "bloom_fxaa", "bloom_cleanup")) {
            assertFalse((boolean) recover.invoke(null, error,
                    net.minecraft.resources.Identifier.parse("presentation-tweaks:" + id)));
            assertTrue((boolean) recover.invoke(null, error, net.minecraft.resources.Identifier.parse("pack:" + id)));
        }
        assertTrue((boolean) recover.invoke(null, error, net.minecraft.resources.Identifier.parse("presentation-tweaks:other")));
    }

    @Test
    void worldAndItemScopesUnwindEvenWhenTheWrappedDrawFails() throws Throwable {
        var world = hook(BloomWorldFrameMixin.class, "pt$world").bindTo(new BloomWorldFrameMixin() {});
        var depth = hook(BloomDepthMixin.class, "presentationTweaks$keepWorldDepth").bindTo(new BloomDepthMixin() {});
        var resolve = hook(BloomItemResolverMixin.class, "pt$item").bindTo(new BloomItemResolverMixin() {});
        var layer = new BloomItemLayerMixin() {};
        var draw = hook(BloomItemLayerMixin.class, "pt$scope").bindTo(layer);
        var note = hook(BloomItemSubmitMixin.class, "pt$note").bindTo(new BloomItemSubmitMixin() {});
        var failure = new IllegalStateException("rejected draw");
        try (var pass = mockStatic(BloomPass.class); var particles = mockStatic(BloomParticles.class)) {
            assertFalse((boolean) depth.invoke(false));
            assertTrue((boolean) depth.invoke(true));
            pass.when(BloomPass::marking).thenReturn(true);
            assertFalse((boolean) depth.invoke(true));
            assertFalse(BloomItemGlow.inWorld());
            Operation<Void> broken = args -> {
                assertTrue(BloomItemGlow.inWorld());
                throw failure;
            };
            assertSame(failure, assertThrows(IllegalStateException.class, () -> { world.invoke(broken); }));
            assertFalse(BloomItemGlow.inWorld());
            assertCalls(particles, () -> BloomParticles.frame(true));
            BloomItemGlow.leave(BloomItemGlow.WEAK_RULE);
            Operation<Void> inner = args -> {
                assertEquals(BloomItemGlow.NONE, BloomItemGlow.current());
                throw failure;
            };
            assertSame(failure, assertThrows(IllegalStateException.class, () -> {
                resolve.invoke(null, null, null, null, null, 0, inner);
            }));
            assertEquals(BloomItemGlow.WEAK_RULE, BloomItemGlow.current());
            layer.presentationTweaks$rule(BloomItemGlow.TORCH_RULE);
            Operation<Void> submit = args -> {
                assertEquals(BloomItemGlow.TORCH_RULE, BloomItemGlow.submitting(BloomItemGlow.TORCH_RULE));
                throw failure;
            };
            assertSame(failure, assertThrows(IllegalStateException.class, () -> {
                draw.invoke(null, null, 1, 2, 3, submit);
            }));
            assertEquals(BloomItemGlow.NONE, BloomItemGlow.submitting(BloomItemGlow.NONE));
            note.invoke((Object) null);
        } finally {
            BloomItemGlow.reloaded();
        }
    }

    @Test
    void markedTypesDoNotInheritTheOriginalLayerAndEntityIdsStartUnset() throws Throwable {
        var state = new BloomCreatureStateMixin() {};
        assertEquals(-1, state.presentationTweaks$entityId());
        state.presentationTweaks$entityId(314);
        assertEquals(314, state.presentationTweaks$entityId());
        var type = new BloomMarkTypeMixin() {};
        var own = hook(BloomMarkTypeMixin.class, "pt$own").bindTo(type);
        assertFalse((boolean) own.invoke(false));
        assertTrue((boolean) own.invoke(true));
        type.presentationTweaks$markOnly();
        assertFalse((boolean) own.invoke(true));
    }

    private static java.lang.reflect.Field field(Class<?> owner, String name) throws NoSuchFieldException {
        Class<?> current = owner;
        while (current != null) {
            for (var field : current.getDeclaredFields()) {
                if (field.getName().equals(name)) {
                    field.setAccessible(true);
                    return field;
                }
            }
            current = current.getSuperclass();
        }
        throw new NoSuchFieldException(name);
    }

    @Test
    void explosionSmokeRestoresItsGreyAndLeavesTheOriginalLightAlone() throws Throwable {
        var owner = BloomExplosionMixin.class;
        var cloud = mock(owner);
        var smoke = hook(owner, "pt$smoke").bindTo(cloud);
        var sky = hook(owner, "pt$skyLight").bindTo(cloud);
        var flame = field(owner, "pt$fire");
        var alpha = field(owner, "alpha");
        assertEquals(17, (int) sky.invoke(17));
        smoke.invoke((Object) null);
        flame.setBoolean(cloud, true);
        field(owner, "pt$grey").setFloat(cloud, 0.4f);
        field(owner, "lifetime").setInt(cloud, 15);
        field(owner, "age").setInt(cloud, 7);
        smoke.invoke((Object) null);
        assertTrue(flame.getBoolean(cloud));
        field(owner, "age").setInt(cloud, 8);
        smoke.invoke((Object) null);
        assertFalse(flame.getBoolean(cloud));
        assertEquals(1f, alpha.getFloat(cloud));
        for (String channel : List.of("rCol", "gCol", "bCol")) {
            assertEquals(0.4f, field(owner, channel).getFloat(cloud));
        }
        assertEquals(17, (int) sky.invoke(17));
    }

    @Test
    void onlyTagsFullyOpaqueParticlesWhileTheMeshPolicyIsEnabled() throws Throwable {
        var owner = BloomParticleTagMixin.class;
        var particle = mock(owner);
        var alpha = field(owner, "alpha");
        var tag = hook(owner, "pt$tag").bindTo(particle);
        try (var glow = mockStatic(BloomParticles.class)) {
            alpha.setFloat(particle, 0.5f);
            tag.invoke((Object) null);
            assertEquals(0.5f, alpha.getFloat(particle));
            alpha.setFloat(particle, 1f);
            tag.invoke((Object) null);
            assertEquals(1f, alpha.getFloat(particle));
            glow.when(BloomParticles::tagging).thenReturn(true);
            tag.invoke((Object) null);
            assertEquals(BloomParticles.TAG, alpha.getFloat(particle));
        }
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
