package io.github.hiveko.presentationtweaks.fxaa;

import com.google.gson.JsonParser;
import com.mojang.blaze3d.framegraph.FrameGraphBuilder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.resource.ResourceHandle;
import io.github.hiveko.presentationtweaks.bloom.BloomItemGlow;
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
        assertThrows(IllegalStateException.class, () -> BloomPass.checkWrites(before, after));
        after.put(output, replacement);
        BloomPass.checkWrites(before, after);
        after.put(PostChain.MAIN_TARGET_ID, replacement);
        assertThrows(IllegalStateException.class, () -> BloomPass.checkWrites(before, after));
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
