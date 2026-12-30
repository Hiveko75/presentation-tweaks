package io.github.hiveko.presentationtweaks.fxaa;

import com.google.gson.JsonParser;
import com.mojang.blaze3d.framegraph.FrameGraphBuilder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.resource.ResourceHandle;
import io.github.hiveko.presentationtweaks.bloom.BloomItemGlow;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import io.github.hiveko.presentationtweaks.mixin.fxaa.PostPassAccessor;
import net.minecraft.client.renderer.PostPass;
import java.util.ArrayList;
import java.io.IOException;
import java.lang.invoke.MethodHandles;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Use a real frame graph with distinct texture identities but no graphics device. */
class BloomPassTest {
    @Test
    void bindsShaderTargetsOnlyDuringAnActiveFrame() throws ReflectiveOperationException, IOException {
        Path resource = Path.of(System.getProperty("bloom.chain"));
        var passes = JsonParser.parseString(Files.readString(resource)).getAsJsonObject().getAsJsonArray("passes");
        assertEquals(7, passes.size());
        var bloom = new BloomPass();
        var lookup = MethodHandles.privateLookupIn(BloomPass.class, MethodHandles.lookup());
        var expected = new LinkedHashMap<Identifier, RenderTarget>();
        List<String> fields = List.of("extract", "near", "wide", "wider", "widest");
        for (int i = 0; i < fields.size(); i++) {
            var target = mock(TextureTarget.class);
            lookup.findVarHandle(BloomPass.class, fields.get(i), TextureTarget.class).set(bloom, target);
            var id = Identifier.parse(passes.get(i).getAsJsonObject().get("output").getAsString());
            expected.put(id, target);
        }
        assertEquals(fields.size(), expected.size());
        var frame = new FrameGraphBuilder();
        var bindings = new Bindings();
        bloom.importTargets(frame, bindings);
        assertTrue(bindings.targets.isEmpty());

        lookup.findVarHandle(BloomPass.class, "chain", PostChain.class).set(bloom, mock(PostChain.class));
        bloom.importTargets(frame, bindings);
        assertEquals(expected, bindings.targets);
        bloom.finish();
        assertFalse(bloom.active());
        var next = new Bindings();
        bloom.importTargets(frame, next);
        assertTrue(next.targets.isEmpty());
    }

    @Test
    void requiresANewHandleForTheResultAndPreservesMain() {
        var frame = new FrameGraphBuilder();
        RenderTarget target = mock(TextureTarget.class);
        ResourceHandle<RenderTarget> main = frame.importExternal("main", target);
        ResourceHandle<RenderTarget> result = frame.importExternal("result", target);
        ResourceHandle<RenderTarget> replacement = frame.importExternal("replacement", target);
        var output = Identifier.parse("presentation-tweaks:result");
        var before = Map.of(PostChain.MAIN_TARGET_ID, main, output, result);
        var after = new LinkedHashMap<>(before);
        assertThrows(IllegalStateException.class, () -> BloomChain.checkWrites(before, after));
        after.put(output, replacement);
        BloomChain.checkWrites(before, after);
        after.put(PostChain.MAIN_TARGET_ID, replacement);
        assertThrows(IllegalStateException.class, () -> BloomChain.checkWrites(before, after));
    }

    @Test
    void checksTheShippedChainAndRejectsBrokenPackOverrides() throws IOException {
        var path = Path.of(System.getProperty("bloom.chain"));
        var passes = readPasses(path);
        BloomChain.validatePasses(passes);
        assertThrows(IllegalStateException.class, () -> BloomChain.validatePasses(passes.subList(1, 7)));
        var clean = readPasses(path.resolveSibling("bloom_cleanup.json"));
        BloomChain.validateCleanUp(clean);
        assertThrows(IllegalStateException.class, () -> BloomChain.validateCleanUp(passes));
        assertThrows(IllegalStateException.class, () -> BloomChain.validateCleanUp(passes.subList(0, 1)));

        var last = passes.getLast();
        var output = last.presentationTweaks$outputTargetId();
        when(last.presentationTweaks$outputTargetId()).thenReturn(PostChain.MAIN_TARGET_ID);
        assertThrows(IllegalStateException.class, () -> BloomChain.validatePasses(passes));
        when(last.presentationTweaks$outputTargetId()).thenReturn(output);
        var inputs = last.presentationTweaks$inputs();
        when(last.presentationTweaks$inputs()).thenReturn(List.of());
        assertThrows(IllegalStateException.class, () -> BloomChain.validatePasses(passes));
        when(last.presentationTweaks$inputs()).thenReturn(inputs);
        BloomChain.validatePasses(passes);
        var uniform = last.presentationTweaks$customUniforms().get("BloomConfig");
        when(uniform.size()).thenAnswer(call -> 16L);
        assertThrows(IllegalStateException.class, () -> BloomChain.validatePasses(passes));
        when(last.presentationTweaks$customUniforms()).thenReturn(Map.of());
        assertThrows(IllegalStateException.class, () -> BloomChain.validatePasses(passes));
    }

    static List<PostPassAccessor> readPasses(Path path) throws IOException {
        var passes = new ArrayList<PostPassAccessor>();
        for (var entry : JsonParser.parseString(Files.readString(path)).getAsJsonObject().getAsJsonArray("passes")) {
            var json = entry.getAsJsonObject();
            var pass = (PostPassAccessor) mock(PostPass.class,
                    org.mockito.Mockito.withSettings().extraInterfaces(PostPassAccessor.class));
            var inputs = new ArrayList<PostPass.Input>();
            for (var input : json.getAsJsonArray("inputs")) {
                var object = input.getAsJsonObject();
                if (object.has("target")) {
                    var target = mock(PostPass.TargetInput.class);
                    when(target.targetId()).thenReturn(Identifier.parse(object.get("target").getAsString()));
                    inputs.add(target);
                }
            }
            when(pass.presentationTweaks$inputs()).thenReturn(inputs);
            when(pass.presentationTweaks$outputTargetId()).thenReturn(Identifier.parse(json.get("output").getAsString()));
            if (json.has("uniforms") && json.getAsJsonObject("uniforms").has("BloomConfig")) {
                var buffer = mock(GpuBuffer.class);
                var config = json.getAsJsonObject("uniforms").getAsJsonArray("BloomConfig");
                when(buffer.size()).thenAnswer(call -> config.size() * 16L);
                when(pass.presentationTweaks$customUniforms()).thenReturn(Map.of("BloomConfig", buffer));
            }
            passes.add(pass);
        }
        return passes;
    }

    @Test
    void resizesAndReleasesAllFiveTargetsAndRecoversAfterFailure() {
        var bloom = new BloomPass();
        var main = mock(RenderTarget.class);
        main.width = 129;
        main.height = 65;
        try (var targets = mockConstruction(TextureTarget.class, (target, call) -> {
            target.width = (int) call.arguments().get(1);
            target.height = (int) call.arguments().get(2);
        })) {
            bloom.prepare(main);
            bloom.prepare(main);
            assertEquals(5, targets.constructed().size());
            assertEquals(33, targets.constructed().getFirst().width);
            assertEquals(3, targets.constructed().getLast().height);
            main.width = 1;
            main.height = 1;
            bloom.prepare(main);
            assertEquals(10, targets.constructed().size());
            assertEquals(1, targets.constructed().getLast().height);
            var failure = new IllegalStateException("simulated render failure");
            BloomPass.skyFailed(failure);
            BloomPass.terrainFailed(failure);
            assertTrue(BloomPass.skyFailure());
            assertFalse(BloomPass.marking());
            bloom.fail(failure);
            assertFalse(bloom.active());
            for (var target : targets.constructed()) verify(target).destroyBuffers();
            bloom.retry();
            assertFalse(BloomPass.skyFailure());
        }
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

    @Test
    void restoresNestedItemRulesAndClearsBothSlotsOnReload() {
        BloomItemGlow.leave(BloomItemGlow.TORCH_RULE);
        byte outer = BloomItemGlow.enter(null);
        assertEquals(BloomItemGlow.NONE, BloomItemGlow.current());
        BloomItemGlow.leave(outer);
        assertEquals(BloomItemGlow.TORCH_RULE, BloomItemGlow.current());
        assertEquals(BloomItemGlow.NONE, BloomItemGlow.submitting(BloomItemGlow.LIST_RULE));
        byte layer = BloomItemGlow.submitting(BloomItemGlow.WEAK_RULE);
        assertEquals(BloomItemGlow.LIST_RULE, layer);
        BloomItemGlow.submitted(layer);
        BloomItemGlow.reloaded();
        assertEquals(BloomItemGlow.NONE, BloomItemGlow.current());
        assertEquals(BloomItemGlow.NONE, BloomItemGlow.submitting(BloomItemGlow.NONE));
    }
}
