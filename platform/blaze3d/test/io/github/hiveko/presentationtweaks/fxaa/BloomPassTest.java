package io.github.hiveko.presentationtweaks.fxaa;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.framegraph.FrameGraphBuilder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.resource.ResourceHandle;
import io.github.hiveko.presentationtweaks.bloom.WorldFormat;
import io.github.hiveko.presentationtweaks.mixin.fxaa.PostPassAccessor;
import java.io.IOException;
import java.lang.invoke.MethodHandles;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/** The glow's passes and pictures on Minecraft 1.21.11 to 26.2, without a graphics device. */
class BloomPassTest {
    private static final Path CHAINS = Path.of("platform/blaze3d/resources/assets/presentation-tweaks/post_effect");

    @Test
    void checksTheShippedChainsAndRejectsBrokenPackOverrides() throws IOException {
        var passes = passes("bloom_fxaa.json");
        BloomChain.validatePasses(passes);
        var shorter = passes.subList(1, 7);
        assertThrows(IllegalStateException.class, () -> BloomChain.validatePasses(shorter));
        var clean = passes("bloom_cleanup.json");
        BloomChain.validateCleanUp(clean);
        assertThrows(IllegalStateException.class, () -> BloomChain.validateCleanUp(passes));
        var last = passes.getLast();
        var output = last.presentationTweaks$outputTargetId();
        when(last.presentationTweaks$outputTargetId()).thenReturn(PostChain.MAIN_TARGET_ID);
        assertThrows(IllegalStateException.class, () -> BloomChain.validatePasses(passes));
        when(last.presentationTweaks$outputTargetId()).thenReturn(output);
        when(last.presentationTweaks$customUniforms()).thenReturn(Map.of());
        assertThrows(IllegalStateException.class, () -> BloomChain.validatePasses(passes));
    }

    /** The world's depth is bound by its sampler name, so each pass that reads the depth must name both pictures. */
    @Test
    void passesThatReadTheDepthNameTheWorldsDepthToo() throws IOException {
        int found = 0;
        for (var entry : json("bloom_fxaa.json").getAsJsonArray("passes")) {
            var names = new ArrayList<String>();
            for (var input : entry.getAsJsonObject().getAsJsonArray("inputs")) {
                names.add(input.getAsJsonObject().get("sampler_name").getAsString());
            }
            assertEquals(names.contains("Depth"), names.contains("WorldDepth"));
            if (names.contains("Depth")) found++;
        }
        assertEquals(2, found);
    }

    @Test
    void sizesImportsAndReleasesTheGlowPictures() throws ReflectiveOperationException {
        var lookup = MethodHandles.privateLookupIn(BloomPass.class, MethodHandles.lookup());
        var format = mock(WorldFormat.class);
        var made = new ArrayList<TextureTarget>();
        when(format.glowTarget(any(), anyInt(), anyInt())).thenAnswer(call -> {
            var target = mock(TextureTarget.class);
            target.width = call.getArgument(1);
            target.height = call.getArgument(2);
            made.add(target);
            return target;
        });
        var current = lookup.findStaticVarHandle(BloomPass.class, "format", WorldFormat.class);
        current.set(format);
        try {
            var bloom = new BloomPass();
            var main = mock(RenderTarget.class);
            main.width = 129;
            main.height = 65;
            bloom.prepare(main);
            bloom.prepare(main);
            assertEquals(5, made.size());
            assertEquals(33, made.getFirst().width);
            assertEquals(3, made.getLast().height);

            var bindings = new Bindings();
            bloom.importTargets(new FrameGraphBuilder(), bindings);
            assertTrue(bindings.targets.isEmpty());
            lookup.findVarHandle(BloomPass.class, "chain", PostChain.class).set(bloom, mock(PostChain.class));
            bloom.importTargets(new FrameGraphBuilder(), bindings);
            assertEquals(made, List.copyOf(bindings.targets.values()));
            assertEquals(List.of(BloomChain.EXTRACT_ID, BloomChain.NEAR_ID, BloomChain.WIDE_ID, BloomChain.WIDER_ID,
                    BloomChain.WIDEST_ID), List.copyOf(bindings.targets.keySet()));

            main.width = 1;
            main.height = 1;
            bloom.prepare(main);
            assertEquals(10, made.size());
            assertEquals(1, made.getLast().height);
            var failure = new IllegalStateException("simulated render failure");
            BloomPass.skyFailed(failure);
            BloomPass.terrainFailed(failure);
            assertTrue(BloomPass.skyFailure());
            bloom.fail(failure);
            assertFalse(bloom.active());
            assertFalse(BloomPass.marking());
            for (var target : made) verify(target).destroyBuffers();
            bloom.retry();
            assertFalse(BloomPass.skyFailure());
        } finally {
            current.set((WorldFormat) null);
        }
    }

    private static JsonObject json(String name) throws IOException {
        return JsonParser.parseString(Files.readString(CHAINS.resolve(name))).getAsJsonObject();
    }

    private static List<PostPassAccessor> passes(String name) throws IOException {
        var passes = new ArrayList<PostPassAccessor>();
        for (var entry : json(name).getAsJsonArray("passes")) {
            var object = entry.getAsJsonObject();
            var pass = (PostPassAccessor) mock(PostPass.class, withSettings().extraInterfaces(PostPassAccessor.class));
            var inputs = new ArrayList<PostPass.Input>();
            for (var input : object.getAsJsonArray("inputs")) {
                var target = mock(PostPass.TargetInput.class);
                var id = Identifier.parse(input.getAsJsonObject().get("target").getAsString());
                when(target.targetId()).thenReturn(id);
                inputs.add(target);
            }
            when(pass.presentationTweaks$inputs()).thenReturn(inputs);
            var output = Identifier.parse(object.get("output").getAsString());
            when(pass.presentationTweaks$outputTargetId()).thenReturn(output);
            if (object.has("uniforms")) {
                long bytes = object.getAsJsonObject("uniforms").getAsJsonArray("BloomConfig").size() * 16L;
                var buffer = mock(GpuBuffer.class);
                when(buffer.size()).thenReturn(bytes);
                when(pass.presentationTweaks$customUniforms()).thenReturn(Map.of("BloomConfig", buffer));
            }
            passes.add(pass);
        }
        return passes;
    }

    private static final class Bindings implements PostChain.TargetBundle {
        private final Map<Identifier, RenderTarget> targets = new LinkedHashMap<>();

        @Override
        public void replace(Identifier id, ResourceHandle<RenderTarget> handle) {
            targets.put(id, handle.get());
        }

        @Override
        public ResourceHandle<RenderTarget> get(Identifier id) {
            throw new AssertionError("Bloom should only supply its own targets");
        }
    }
}
