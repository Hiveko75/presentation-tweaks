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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DepthCaptureTest {
    private static final String LABEL = "PT Bloom world depth";
    private static final int USAGE = GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING;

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

    // TextureFormat became GpuFormat in 26.2. Use real constants from the target's API.
    private static Object format(String legacy, String modern) throws NoSuchMethodException {
        var type = GpuTexture.class.getMethod("getFormat").getReturnType();
        return Arrays.stream(type.getEnumConstants())
                .filter(value -> value instanceof Enum<?> entry && (legacy.equals(entry.name()) || modern.equals(entry.name())))
                .findFirst().orElseThrow();
    }

    @BeforeEach
    void useDepthFormat() throws NoSuchMethodException {
        var depth = format("DEPTH32", "D32_FLOAT");
        doReturn(depth).when(source).getFormat();
        doReturn(depth).when(copy).getFormat();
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
            when(device.createTexture(LABEL, USAGE, source.getFormat(), 640, 360, 1, 1)).thenReturn(copy);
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
            var depth = source.getFormat();
            verify(device).createTexture(LABEL, USAGE, depth, 640, 360, 1, 1);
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
    void replacesDepthWhenSizeOrFormatChanges() throws NoSuchMethodException {
        var resized = texture(800, 360);
        var resizedView = mock(GpuTextureView.class);
        var taller = texture(800, 480);
        var tallerView = mock(GpuTextureView.class);
        var replacement = texture(800, 480);
        var depth = source.getFormat();
        when(resized.getFormat()).thenReturn(depth);
        when(taller.getFormat()).thenReturn(depth);
        when(replacement.getFormat()).thenReturn(depth);
        when(main.getDepthTexture()).thenReturn(source);
        try (var bloom = mockStatic(BloomPass.class); var game = mockStatic(FxaaGame.class);
             var render = mockStatic(RenderSystem.class, RETURNS_DEEP_STUBS)) {
            game.when(() -> FxaaGame.mainTarget(renderer)).thenReturn(main);
            bloom.when(BloomPass::marking).thenReturn(true);
            var device = RenderSystem.getDevice();
            when(device.createTexture(LABEL, USAGE, depth, 640, 360, 1, 1)).thenReturn(copy);
            when(device.createTexture(LABEL, USAGE, depth, 800, 360, 1, 1)).thenReturn(resized);
            when(device.createTexture(LABEL, USAGE, depth, 800, 480, 1, 1)).thenReturn(taller, replacement);
            when(device.createTextureView(taller)).thenReturn(tallerView);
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

            when(source.getHeight(0)).thenReturn(480);
            WorldDepth.beginFrame();
            WorldDepth.keep(renderer);
            verify(resizedView).close();
            verify(resized).close();
            verify(device.createCommandEncoder()).copyTextureToTexture(source, taller, 0, 0, 0, 0, 0, 800, 480);

            // Simulate a stale copy of the right size but the wrong format.
            doReturn(format("RGBA8", "RGBA8_UNORM")).when(taller).getFormat();
            WorldDepth.beginFrame();
            WorldDepth.keep(renderer);
            verify(tallerView).close();
            verify(taller).close();
            verify(device, times(2)).createTexture(LABEL, USAGE, depth, 800, 480, 1, 1);
            verify(device.createCommandEncoder()).copyTextureToTexture(source, replacement, 0, 0, 0, 0, 0, 800, 480);
        }
    }

    @Test
    void retriesAnIncompleteCaptureEvenIfTheFailedFrameSkipsThePass() {
        var incomplete = texture(640, 360);
        var depth = source.getFormat();
        when(incomplete.getFormat()).thenReturn(depth);
        var allocation = new IllegalStateException("texture allocation failed");
        var missingView = new IllegalStateException("view allocation failed");
        when(main.getDepthTexture()).thenReturn(source);
        try (var bloom = mockStatic(BloomPass.class); var game = mockStatic(FxaaGame.class);
             var render = mockStatic(RenderSystem.class, RETURNS_DEEP_STUBS)) {
            game.when(() -> FxaaGame.mainTarget(renderer)).thenReturn(main);
            bloom.when(BloomPass::marking).thenReturn(true);
            var device = RenderSystem.getDevice();
            when(device.createTexture(LABEL, USAGE, depth, 640, 360, 1, 1))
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
            verify(device, times(3)).createTexture(LABEL, USAGE, depth, 640, 360, 1, 1);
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
