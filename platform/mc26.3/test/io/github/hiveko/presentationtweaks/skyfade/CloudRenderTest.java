package io.github.hiveko.presentationtweaks.skyfade;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import io.github.hiveko.presentationtweaks.skyfade.config.SkyFadeConfig;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.renderer.CloudRenderer;
import org.junit.jupiter.api.Test;
import io.github.hiveko.presentationtweaks.skyfade.mixin.LevelRendererMixin;
import com.mojang.blaze3d.framegraph.FrameGraphBuilder;
import com.mojang.blaze3d.framegraph.FramePass;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.state.OptionsRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import static io.github.hiveko.presentationtweaks.StaticCalls.assertCalls;

class CloudRenderTest {
    @Test
    void skipsInvisibleCloudsAndCopiesTheCurrentWorldBeforeDrawing() throws Throwable {
        var owner = LevelRendererMixin.class;
        var renderer = mock(owner);
        var lookup = MethodHandles.privateLookupIn(owner, MethodHandles.lookup());
        var copy = lookup.findVirtual(owner, "skyFade$copySky", MethodType.methodType(void.class,
                CallbackInfo.class, FrameGraphBuilder.class)).bindTo(renderer);
        var draw = lookup.findVirtual(owner, "skyFade$drawClouds",
                MethodType.methodType(void.class, CallbackInfo.class)).bindTo(renderer);
        var targets = mock(LevelTargetBundle.class);
        var options = mock(OptionsRenderState.class);
        var state = mock(LevelRenderState.class);
        var clouds = mock(CloudRenderer.class);
        var main = mock(RenderTarget.class);
        var frame = mock(FrameGraphBuilder.class);
        var pass = mock(FramePass.class);
        var textures = new FrameGraphBuilder();
        targets.main = textures.importExternal("before", main);
        var updated = textures.importExternal("after", main);
        lookup.findVarHandle(owner, "targets", LevelTargetBundle.class).set(renderer, targets);
        lookup.findVarHandle(owner, "levelRenderState", LevelRenderState.class).set(renderer, state);
        lookup.findVarHandle(owner, "optionsRenderState", OptionsRenderState.class).set(renderer, options);
        lookup.findVarHandle(owner, "cloudRenderer", CloudRenderer.class).set(renderer, clouds);
        try (var sky = mockStatic(SkyFade.class); var capture = mockStatic(SkyCopy.class);
             var texture = mockStatic(CloudTexture.class)) {
            copy.invoke(null, frame);
            verifyNoInteractions(frame);
            sky.when(SkyFade::active).thenReturn(true);
            when(frame.addPass("sky_fade_copy_sky")).thenReturn(pass);
            when(pass.readsAndWrites(targets.main)).thenReturn(updated);
            copy.invoke(null, frame);
            assertSame(updated, targets.main);
            var task = org.mockito.ArgumentCaptor.forClass(Runnable.class);
            verify(pass).executes(task.capture());
            task.getValue().run();
            assertCalls(capture, () -> SkyCopy.copyFrom(main));
            draw.invoke((CallbackInfo) null);
            texture.when(CloudTexture::wanted).thenReturn(true);
            options.cloudStatus = CloudStatus.OFF;
            draw.invoke((CallbackInfo) null);
            options.cloudStatus = java.util.Arrays.stream(CloudStatus.values())
                    .filter(s -> s != CloudStatus.OFF).findFirst().orElseThrow();
            draw.invoke((CallbackInfo) null);
            state.cloudColor = 0xffabcdef;
            draw.invoke((CallbackInfo) null);
            assertCalls(texture, () -> CloudTexture.draw(clouds, options.cloudStatus, main));
            var failure = new IllegalStateException("cloud draw unavailable");
            texture.when(() -> CloudTexture.draw(clouds, options.cloudStatus, main)).thenThrow(failure);
            draw.invoke((CallbackInfo) null);
            assertCalls(texture, () -> CloudTexture.fail(failure));
        }
    }

    @Test
    void ignoresMissingInputsAndExposesOnlyCompletedFrames() {
        var main = mock(RenderTarget.class, RETURNS_DEEP_STUBS);
        var renderer = mock(CloudRenderer.class);
        var status = java.util.Arrays.stream(CloudStatus.values()).filter(mode -> mode != CloudStatus.OFF).findFirst().orElseThrow();
        var source = main.getColorTexture();
        var depth = main.getDepthTexture();
        try (var system = mockStatic(RenderSystem.class, RETURNS_DEEP_STUBS);
             var sky = mockStatic(SkyFade.class);
             var config = mockStatic(SkyFadeConfig.class);
             var targets = mockConstruction(TextureTarget.class, withSettings().defaultAnswer(RETURNS_DEEP_STUBS),
                     (picture, call) -> {
                         picture.width = (int) call.arguments().get(1);
                         picture.height = (int) call.arguments().get(2);
                     })) {
            assertFalse(CloudTexture.wanted());
            config.when(SkyFadeConfig::cloudsSmoothActive).thenReturn(true);
            assertFalse(CloudTexture.wanted());
            sky.when(SkyFade::skyReady).thenReturn(true);
            assertTrue(CloudTexture.wanted());
            CloudTexture.newFrame();
            CloudTexture.draw(renderer, status, main);
            CloudTexture.gameDrew();
            CloudTexture.draw(null, status, main);
            CloudTexture.draw(renderer, status, null);
            CloudTexture.draw(renderer, status, mock(RenderTarget.class));
            when(source.isClosed()).thenReturn(true, false);
            when(depth.isClosed()).thenReturn(true, false);
            for (int i = 0; i < 3; i++) CloudTexture.draw(renderer, status, main);
            when(source.getWidth(0)).thenReturn(800);
            CloudTexture.draw(renderer, status, main);
            assertNull(CloudTexture.color());
            assertNull(CloudTexture.depth());
            verifyNoInteractions(renderer);
            when(source.getHeight(0)).thenReturn(600);
            CloudTexture.gameDrew();
            CloudTexture.draw(renderer, status, main);
            var first = targets.constructed().getFirst();
            assertSame(first.getColorTextureView(), CloudTexture.color());
            assertSame(first.getDepthTextureView(), CloudTexture.depth());
            CloudTexture.draw(renderer, status, main);
            verify(renderer, times(2)).render(eq(status), any());
            assertEquals(1, targets.constructed().size());
            when(source.getHeight(0)).thenReturn(610);
            CloudTexture.gameDrew();
            CloudTexture.draw(renderer, status, main);
            verify(first).destroyBuffers();
            when(source.getWidth(0)).thenReturn(810);
            CloudTexture.draw(renderer, status, main);
            assertEquals(3, targets.constructed().size());
            doThrow(new IllegalStateException("simulated failure")).when(renderer).render(eq(status), any());
            CloudTexture.draw(renderer, status, main);
            assertNull(CloudTexture.color());
            assertFalse(CloudTexture.wanted());
        }
    }
}
