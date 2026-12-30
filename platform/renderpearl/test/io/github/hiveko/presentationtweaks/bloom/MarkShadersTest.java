package io.github.hiveko.presentationtweaks.bloom;

import static org.junit.jupiter.api.Assertions.*;

import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.List;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

class MarkShadersTest {
    @Test
    void bodyMarksAreConsumedOnceAndTheEndFlashClearsPendingMarks() {
        CelestialMark.SUN.start();
        assertSame(CelestialMark.SUN, CelestialMark.take());
        assertSame(CelestialMark.NONE, CelestialMark.take());
        CelestialMark.MOON.start();
        CelestialMark.NONE.start();
        assertSame(CelestialMark.NONE, CelestialMark.take());
        assertNull(ParticleVariants.guard(null, dark -> fail()));
        assertFalse(MarkShaders.acceptsParticle(java.util.List.of(), Map.of(), true));
    }

    @Test
    void variantsReuseIdentityButRecompileAfterReload() {
        var cache = new ParticleVariants<String>(2);
        var attempts = new AtomicInteger();
        var seen = new HashSet<String>();
        for (int id = 0; id < 8; id++) {
            String name = "mark" + id;
            assertTrue(seen.add(cache.select("base", (id & 2) != 0, (id & 1) != 0, id / 4,
                    () -> name, variant -> attempts.incrementAndGet())));
        }
        assertEquals(8, attempts.get());
        assertEquals("mark0", cache.select("base", false, false, 0, () -> fail(), v -> fail()));
        cache.reloaded();
        assertThrows(IllegalStateException.class, () -> cache.select("base", false, false, 0,
                () -> fail(), v -> { throw new IllegalStateException(); }));
        assertEquals("mark0", cache.select("base", false, false, 0, () -> fail(), v -> attempts.incrementAndGet()));
        assertEquals(9, attempts.get());
        assertEquals("other", cache.select("other", true, false, 1, () -> null, v -> fail()));
    }

    @Test
    void shaderVariantsKeepVertexAndOnlyAcceptSupportedCutouts() {
        assertEquals("", MarkShaders.cutout(null));
        assertNull(MarkShaders.cutout("NaN"));
        assertNull(MarkShaders.cutout("bad"));
        assertNull(MarkShaders.cutout("0.4"));
        assertEquals("0.1", MarkShaders.cutout("0.10"));
        var vertex = Identifier.withDefaultNamespace("core/entity");
        var fragment = Identifier.withDefaultNamespace("core/mark");
        var shaders = MarkShaders.shaders(Map.of(ShaderType.VERTEX, vertex), fragment);
        assertEquals(vertex, shaders.get(ShaderType.VERTEX));
        assertEquals(fragment, shaders.get(ShaderType.FRAGMENT));
        var pack = new MarkShaders.Rules(true, true, "0.1", GpuFormat.RGBA16_FLOAT);
        assertEquals("_pt_bloom_creature_mark_dark_cull_cutout_0_1_rgba16_float", pack.suffix());
        assertEquals("0.1", MarkShaders.creature(pack).values().get("PT_SOURCE_CUTOUT"));
        var plain = new MarkShaders.Rules(false, false, "", null);
        assertEquals("_pt_bloom_creature_mark", plain.suffix());
        assertFalse(MarkShaders.creature(plain).flags().contains("PT_BLOOM_DARK"));
        assertTrue(MarkShaders.creature(pack).flags().contains("PT_BLOOM_DARK"));
        assertEquals(3, MarkShaders.particle(true, true).flags().size());
        assertEquals(1, MarkShaders.particle(false, false).flags().size());
    }

    @Test
    void rejectsResourcePackStagesAndIncompatibleParticleBlending() {
        var target = mock(ColorTargetState.class);
        var targets = List.of(target);
        var particle = Identifier.withDefaultNamespace("core/particle");
        var shaders = Map.of(ShaderType.VERTEX, particle, ShaderType.FRAGMENT, particle);
        assertFalse(MarkShaders.acceptsParticle(targets, shaders, false));
        when(target.writeAlpha()).thenReturn(true);
        assertFalse(MarkShaders.acceptsParticle(targets, Map.of(), true));
        assertFalse(MarkShaders.acceptsParticle(targets, Map.of(ShaderType.FRAGMENT, particle), false));
        when(target.blendFunction()).thenReturn(Optional.empty());
        assertTrue(MarkShaders.acceptsParticle(targets, shaders, false));
        assertFalse(MarkShaders.acceptsParticle(targets, shaders, true));
        when(target.blendFunction()).thenReturn(Optional.of(BlendFunction.TRANSLUCENT));
        assertTrue(MarkShaders.acceptsParticle(targets, shaders, true));
        assertFalse(MarkShaders.acceptsParticle(targets, shaders, false));
        assertFalse(MarkShaders.acceptsParticle(List.of(target, target), shaders, true));
    }

    @Test
    void frameCoversTheWholeBackingWithoutChangingHeldItems() {
        for (int variant : new int[] {MarkShaders.FRAME, MarkShaders.FRAME_DARK}) {
            var frame = MarkShaders.item(variant);
            assertFalse(frame.flags().contains("PT_BLOOM_ITEM"));
            assertTrue(frame.flags().contains("PT_BLOOM_FRAME"));
            assertEquals(variant == MarkShaders.FRAME_DARK, frame.flags().contains("PT_BLOOM_DARK"));
            assertEquals("0.25", frame.values().get("PT_BLOOM_ITEM_GAIN"));
            assertFalse(frame.values().containsKey("PT_BLOOM_ITEM_LOW"));
            assertFalse(frame.values().containsKey("PT_BLOOM_ITEM_HIGH"));
            assertEquals(-1, MarkTypes.slot(0, variant, GpuFormat.RGBA16_FLOAT));
        }
        for (int variant : new int[] {BloomItemGlow.WEAK_RULE + 3, BloomItemGlow.WEAK_RULE + 9}) {
            var held = MarkShaders.item(variant);
            assertFalse(held.flags().contains("PT_BLOOM_FRAME"));
            assertEquals("0.25", held.values().get("PT_BLOOM_ITEM_GAIN"));
            assertTrue(held.values().containsKey("PT_BLOOM_ITEM_LOW"));
            assertTrue(held.values().containsKey("PT_BLOOM_ITEM_HIGH"));
        }
    }

    @Test
    void eachAtlasAndFormatHasIndependentSlots() {
        var slots = new HashSet<Integer>();
        for (var format : new GpuFormat[] {GpuFormat.RGBA16_FLOAT, GpuFormat.RGBA32_FLOAT}) {
            for (int atlas = 0; atlas < 2; atlas++) {
                for (int variant = 0; variant < BloomItemGlow.VARIANTS; variant++) {
                    assertTrue(slots.add(MarkTypes.slot(atlas, variant, format)));
                    assertEquals(variant >= 6, MarkShaders.item(variant).flags().contains("PT_BLOOM_DARK"));
                }
            }
        }
        assertEquals(-1, MarkTypes.slot(-1, 0, null));
        assertEquals(-1, MarkTypes.slot(2, 0, null));
        assertEquals(-1, MarkTypes.slot(0, -1, null));
        assertEquals(-1, MarkTypes.slot(1, BloomItemGlow.VARIANTS, null));
    }
}
