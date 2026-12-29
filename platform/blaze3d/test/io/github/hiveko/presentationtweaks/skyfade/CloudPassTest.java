package io.github.hiveko.presentationtweaks.skyfade;

import static io.github.hiveko.presentationtweaks.StaticCalls.assertCalls;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import io.github.hiveko.presentationtweaks.skyfade.config.SkyFadeConfig;
import org.junit.jupiter.api.Test;

class CloudPassTest {
    @Test
    void schedulesTheGamesCloudParametersOnlyForTheCurrentFrame() throws Throwable {
        var owner = io.github.hiveko.presentationtweaks.skyfade.mixin.LevelRendererMixin.class;
        var renderer = mock(owner);
        var lookup = java.lang.invoke.MethodHandles.privateLookupIn(owner, java.lang.invoke.MethodHandles.lookup());
        var methods = java.util.Arrays.asList(owner.getDeclaredMethods());
        var copy = lookup.unreflect(methods.stream().filter(m -> m.getName().endsWith("$copySky"))
                .findFirst().orElseThrow()).bindTo(renderer);
        var note = lookup.unreflect(methods.stream().filter(m -> m.getName().endsWith("$noteClouds"))
                .findFirst().orElseThrow()).bindTo(renderer);
        var frame = mock(com.mojang.blaze3d.framegraph.FrameGraphBuilder.class);
        var type = net.minecraft.client.renderer.CloudRenderer.class;
        var calls = new java.util.ArrayList<java.util.List<Object>>();
        var clouds = mock(type, invocation -> {
            if (invocation.getMethod().getName().equals("render")) {
                calls.add(java.util.Arrays.asList(invocation.getArguments()));
            }
            return RETURNS_DEFAULTS.answer(invocation);
        });
        lookup.findVarHandle(owner, "cloudRenderer", type).set(renderer, clouds);
        var camera = net.minecraft.world.phys.Vec3.ZERO;
        var status = net.minecraft.client.CloudStatus.OFF;
        var pending = new java.util.concurrent.atomic.AtomicReference<java.util.function.Supplier<Runnable>>();
        try (var pass = mockStatic(CloudPass.class)) {
            pass.when(() -> CloudPass.add(eq(frame), isNull(), isNull(), any())).thenAnswer(call -> {
                pending.set(call.getArgument(3));
                return null;
            });
            copy.invoke(null, frame, null);
            assertNull(pending.get().get());
            if (note.type().parameterCount() == 9) {
                note.invoke(frame, status, camera, 45L, 0.25f, 27, 128f, 12, null);
            } else {
                note.invoke(frame, status, camera, 45L, 0.25f, 27, 128f, null);
            }
            assertTrue(calls.isEmpty());
            pending.get().get().run();
            assertEquals(1, calls.size());
            var expected = new java.util.ArrayList<Object>(java.util.List.of(27, status, 128f, camera, 45L, 0.25f));
            if (note.type().parameterCount() == 9) expected.add(3, 12);
            assertEquals(expected, calls.getFirst());
            copy.invoke(null, frame, null);
            assertNull(pending.get().get());
        }
    }

    @Test
    void resolvesTheCloudCallbackOnlyAfterTheSkyCopyRuns() {
        var frame = mock(com.mojang.blaze3d.framegraph.FrameGraphBuilder.class);
        var pass = mock(com.mojang.blaze3d.framegraph.FramePass.class);
        var targets = mock(net.minecraft.client.renderer.LevelTargetBundle.class);
        var textures = new com.mojang.blaze3d.framegraph.FrameGraphBuilder();
        var main = mock(RenderTarget.class);
        targets.main = textures.importExternal("before", main);
        var updated = textures.importExternal("after", main);
        var fetched = new java.util.concurrent.atomic.AtomicBoolean();
        try (var sky = mockStatic(SkyFade.class); var cloud = mockStatic(CloudTexture.class)) {
            CloudPass.add(frame, targets, null, () -> fail());
            verifyNoInteractions(frame);
            sky.when(SkyFade::active).thenReturn(true);
            when(frame.addPass("sky_fade_copy_sky")).thenReturn(pass);
            when(pass.readsAndWrites(targets.main)).thenReturn(updated);
            CloudPass.add(frame, targets, null, () -> {
                assertCalls(cloud, () -> CloudTexture.copySky(main));
                fetched.set(true);
                return null;
            });
            assertSame(updated, targets.main);
            assertFalse(fetched.get());
            var task = org.mockito.ArgumentCaptor.forClass(Runnable.class);
            verify(pass).executes(task.capture());
            task.getValue().run();
            assertTrue(fetched.get());
        }
    }

    @Test
    void cloudFailureRestoresFogAndStopsFurtherCopies() {
        var main = mock(RenderTarget.class);
        var target = mock(TextureTarget.class);
        var before = mock(GpuBufferSlice.class);
        var fog = mock(GpuBufferSlice.class);
        try (var config = mockStatic(SkyFadeConfig.class);
             var sky = mockStatic(SkyFade.class);
             var texture = mockStatic(CloudTexture.class);
             var system = mockStatic(RenderSystem.class)) {
            system.when(RenderSystem::getShaderFog).thenReturn(before);
            CloudPass.newFrame();
            CloudPass.draw(main, fog, () -> fail());
            config.when(SkyFadeConfig::cloudsSmoothActive).thenReturn(true);
            CloudPass.draw(main, fog, () -> fail());
            sky.when(SkyFade::skyReady).thenReturn(true);
            CloudPass.draw(main, fog, () -> fail());
            assertFalse(CloudPass.drawn());
            CloudTarget.INSTANCE.select(() -> main);
            CloudPass.draw(main, fog, null);
            CloudPass.draw(null, fog, () -> fail());
            CloudPass.draw(main, fog, () -> fail());
            texture.when(() -> CloudTexture.prepare(main)).thenReturn(target);
            CloudPass.draw(main, fog, () -> assertSame(target, CloudTarget.INSTANCE.select(() -> fail())));
            assertTrue(CloudPass.drawn());
            CloudPass.newFrame();
            assertFalse(CloudPass.drawn());
            CloudTarget.INSTANCE.select(() -> main);
            CloudPass.draw(main, fog, () -> { throw new IllegalStateException("simulated cloud failure"); });
            assertFalse(CloudPass.drawn());
            assertCalls(system, () -> RenderSystem.setShaderFog(before), times(2));
            assertCalls(system, () -> RenderSystem.setShaderFog(fog), times(2));
            CloudPass.draw(main, fog, () -> fail());
        }
    }
}
