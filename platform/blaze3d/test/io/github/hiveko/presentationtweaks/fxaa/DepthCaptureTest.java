package io.github.hiveko.presentationtweaks.fxaa;

import static io.github.hiveko.presentationtweaks.StaticCalls.assertCalls;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import io.github.hiveko.presentationtweaks.mixin.fxaa.PostPassAccessor;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.PostPass;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class DepthCaptureTest {

    private final GameRenderer renderer = mock(GameRenderer.class);
    private final RenderTarget main = mock(RenderTarget.class);
    private final GpuTexture source = texture(640, 360);
    private final GpuTexture copy = texture(640, 360);
    private final GpuTextureView view = mock(GpuTextureView.class);

    @BeforeAll
    static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static GpuTexture texture(int width, int height) {
        var texture = mock(GpuTexture.class);
        when(texture.getWidth(0)).thenReturn(width);
        when(texture.getHeight(0)).thenReturn(height);
        return texture;
    }

    private static PostPass passWith(List<PostPass.Input> inputs) {
        var pass = mock(PostPass.class, withSettings().extraInterfaces(PostPassAccessor.class));
        when(((PostPassAccessor) pass).presentationTweaks$inputs()).thenReturn(inputs);
        return pass;
    }

    @AfterEach
    void release() {
        WorldDepth.release();
    }

    @Test
    void replacesOnlyTheWorldSamplerAndRejectsStaleDepth() {
        when(main.getDepthTexture()).thenReturn(source);
        var original = mock(GpuTextureView.class);
        var normal = mock(PostPass.Input.class);
        var world = mock(PostPass.Input.class);
        when(world.samplerName()).thenReturn("WorldDepth");
        when(world.texture(Map.of())).thenReturn(original);
        when(world.bilinear()).thenReturn(true);
        var inputs = new ArrayList<>(List.of(normal, world));
        var passes = List.of(passWith(inputs));
        try (var bloom = mockStatic(BloomPass.class); var game = mockStatic(FxaaGame.class);
             var render = mockStatic(RenderSystem.class, RETURNS_DEEP_STUBS)) {
            game.when(() -> FxaaGame.mainTarget(renderer)).thenReturn(main);
            var device = RenderSystem.getDevice();
            when(device.createTexture(anyString(), anyInt(), any(), anyInt(), anyInt(), anyInt(), anyInt())).thenReturn(copy);
            when(device.createTextureView(copy)).thenReturn(view);
            WorldDepth.beginFrame();
            WorldDepth.keep(renderer);
            assertThrows(IllegalStateException.class, () -> WorldDepth.prepare(passes));
            bloom.when(BloomPass::marking).thenReturn(true);
            WorldDepth.keep(renderer);
            WorldDepth.prepare(passes);
            var mapped = inputs.getLast();
            assertNotSame(world, mapped);
            assertSame(normal, inputs.getFirst());
            assertEquals("WorldDepth", mapped.samplerName());
            assertTrue(mapped.bilinear());
            assertSame(view, mapped.texture(Map.of()));
            mapped.addToPass(null, Map.of());
            mapped.cleanup(Map.of());
            verify(world).addToPass(null, Map.of());
            verify(world).cleanup(Map.of());
            WorldDepth.beginFrame();
            assertThrows(IllegalStateException.class, () -> WorldDepth.prepare(passes));
            WorldDepth.keep(renderer);
            WorldDepth.prepare(passes);
            assertSame(mapped, inputs.getLast());
            verify(device).createTextureView(copy);
            verify(device.createCommandEncoder(), times(2)).copyTextureToTexture(source, copy, 0, 0, 0, 0, 0, 640, 360);
            when(view.isClosed()).thenReturn(true);
            assertSame(original, mapped.texture(Map.of()));
            WorldDepth.release();
            verify(view).close();
            verify(copy).close();
            assertSame(original, mapped.texture(Map.of()));
            when(main.getDepthTexture()).thenReturn(null);
            WorldDepth.keep(renderer);
            assertThrows(IllegalStateException.class, () -> WorldDepth.prepare(passes));
        }
    }

    @Test
    void replacesDepthWhenSizeOrFormatChanges() throws ReflectiveOperationException {
        var resized = texture(800, 360);
        var resizedView = mock(GpuTextureView.class);
        var replacement = texture(800, 360);
        when(main.getDepthTexture()).thenReturn(source);
        try (var bloom = mockStatic(BloomPass.class); var game = mockStatic(FxaaGame.class);
             var render = mockStatic(RenderSystem.class, RETURNS_DEEP_STUBS)) {
            game.when(() -> FxaaGame.mainTarget(renderer)).thenReturn(main);
            bloom.when(BloomPass::marking).thenReturn(true);
            var device = RenderSystem.getDevice();
            when(device.createTexture(anyString(), anyInt(), any(), anyInt(), anyInt(), anyInt(), anyInt()))
                    .thenReturn(copy, resized, replacement);
            when(device.createTextureView(copy)).thenReturn(view);
            when(device.createTextureView(resized)).thenReturn(resizedView);
            WorldDepth.beginFrame();
            WorldDepth.keep(renderer);
            when(source.getWidth(0)).thenReturn(800);
            WorldDepth.beginFrame();
            WorldDepth.keep(renderer);
            verify(view).close();
            verify(copy).close();
            verify(device.createCommandEncoder()).copyTextureToTexture(source, resized, 0, 0, 0, 0, 0, 800, 360);

            // The enum changed from TextureFormat to GpuFormat in 26.2.
            var type = GpuTexture.class.getMethod("getFormat").getReturnType();
            var depth = Arrays.stream(type.getEnumConstants())
                    .filter(value -> value instanceof Enum<?> format
                            && ("D32_FLOAT".equals(format.name()) || "DEPTH32".equals(format.name())))
                    .findFirst().orElseThrow();
            doReturn(depth).when(source).getFormat();
            WorldDepth.beginFrame();
            WorldDepth.keep(renderer);
            verify(resizedView).close();
            verify(resized).close();
            verify(device.createCommandEncoder()).copyTextureToTexture(source, replacement, 0, 0, 0, 0, 0, 800, 360);
        }
    }

    @Test
    void retriesAnIncompleteCaptureEvenIfTheFailedFrameSkipsThePass() {
        var incomplete = texture(640, 360);
        var allocation = new IllegalStateException("texture allocation failed");
        var missingView = new IllegalStateException("view allocation failed");
        when(main.getDepthTexture()).thenReturn(source);
        try (var bloom = mockStatic(BloomPass.class); var game = mockStatic(FxaaGame.class);
             var render = mockStatic(RenderSystem.class, RETURNS_DEEP_STUBS)) {
            game.when(() -> FxaaGame.mainTarget(renderer)).thenReturn(main);
            bloom.when(BloomPass::marking).thenReturn(true);
            var device = RenderSystem.getDevice();
            when(device.createTexture(anyString(), anyInt(), any(), anyInt(), anyInt(), anyInt(), anyInt()))
                    .thenThrow(allocation).thenReturn(incomplete, copy);
            when(device.createTextureView(incomplete)).thenThrow(missingView);
            when(device.createTextureView(copy)).thenReturn(view);
            WorldDepth.beginFrame();
            WorldDepth.keep(renderer);
            assertCalls(bloom, () -> BloomPass.depthFailed(allocation));
            assertThrows(IllegalStateException.class, () -> WorldDepth.prepare(List.of()));
            WorldDepth.beginFrame();
            WorldDepth.keep(renderer);
            assertCalls(bloom, () -> BloomPass.depthFailed(missingView));
            assertThrows(IllegalStateException.class, () -> WorldDepth.prepare(List.of()));
            verify(device, never()).createCommandEncoder();

            // Skip configure/fail and its release, as when a frame is abandoned before the bloom pass.
            WorldDepth.beginFrame();
            WorldDepth.keep(renderer);
            verify(incomplete).close();
            verify(device).createTextureView(copy);
            verify(device.createCommandEncoder()).copyTextureToTexture(source, copy, 0, 0, 0, 0, 0, 640, 360);
            var world = mock(PostPass.Input.class);
            when(world.samplerName()).thenReturn("WorldDepth");
            var inputs = new ArrayList<>(List.of(world));
            WorldDepth.prepare(List.of(passWith(inputs)));
            assertSame(view, inputs.getFirst().texture(Map.of()));
        }
    }
}
