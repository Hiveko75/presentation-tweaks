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
