package io.github.hiveko.presentationtweaks.bloom;

import static org.junit.jupiter.api.Assertions.*;

import com.mojang.renderpearl.api.pipeline.ShaderType;
import io.github.hiveko.presentationtweaks.mixin.bloom.BloomQuadMixin;
import io.github.hiveko.presentationtweaks.mixin.bloom.BloomShaderSourceMixin;
import io.github.hiveko.presentationtweaks.mixin.bloom.CelestialBodyMixin;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Map;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

class ShaderHooksTest {
    @Test
    void routesOnlyKnownShadersAndWithdrawsUnsupportedReplacements() throws Throwable {
        var owner = new BloomShaderSourceMixin() {};
        var lookup = MethodHandles.privateLookupIn(BloomShaderSourceMixin.class, MethodHandles.lookup());
        var patch = lookup.findVirtual(BloomShaderSourceMixin.class, "pt$source",
                MethodType.methodType(String.class, String.class, Identifier.class, ShaderType.class)).bindTo(owner);
        var item = Identifier.withDefaultNamespace("core/item");
        var particle = Identifier.withDefaultNamespace("core/particle");
        var terrain = Identifier.fromNamespaceAndPath("sodium", "blocks/block_layer_opaque");
        var other = Identifier.fromNamespaceAndPath("sodium", "core/particle");
        var vertex = ShaderType.VERTEX;
        var fragment = ShaderType.FRAGMENT;
        String itemSource = "layout(location = 5) out vec2 texCoord0;\nlightMapColor = sample_lightmap(Sampler2, UV2);";
        String particleSource = "layout(location = 3) out vec4 vertexColor;\nvertexColor = Color * sample_lightmap(Sampler2, UV2);";
        String particleOutput = "layout(location = 3) in vec4 vertexColor;\nfragColor = calculateFinalColor(color);";
        BloomShaderGate.candidate(owner);
        BloomShaderGate.installed();
        assertSame(itemSource, patch.invoke(itemSource, item, fragment));
        assertNull(patch.invoke(null, terrain, vertex));
        assertNull(patch.invoke(null, item, vertex));
        assertFalse(BloomShaderGate.itemVertex());
        assertEquals(BloomShaderSource.itemVertex(itemSource), patch.invoke(itemSource, item, vertex));
        assertTrue(BloomShaderGate.itemVertex());
        assertSame(particleSource, patch.invoke(particleSource, other, vertex));
        assertEquals(BloomShaderSource.particleVertex(particleSource), patch.invoke(particleSource, particle, vertex));
        assertFalse(BloomShaderGate.particles());
        assertEquals(BloomShaderSource.particleFragment(particleOutput), patch.invoke(particleOutput, particle, fragment));
        assertTrue(BloomShaderGate.particles());
        assertEquals("modified", patch.invoke("modified", particle, vertex));
        assertFalse(BloomShaderGate.particles());
        String vs = "layout(location = 1) out vec2 v_TexCoord;\n_vert_init();";
        String fs = "layout(location = 1) in vec2 v_TexCoord;\nfragColor = calculateFinalColor(color);";
        assertEquals(BloomShaderSource.vertex(vs), patch.invoke(vs, terrain, vertex));
        assertEquals(BloomShaderSource.fragment(fs), patch.invoke(fs, terrain, fragment));
    }

    @Test
    void flashDoesNotInheritTheMoonMark() throws Throwable {
        var owner = new CelestialBodyMixin() {};
        var lookup = MethodHandles.privateLookupIn(CelestialBodyMixin.class, MethodHandles.lookup());
        var signature = MethodType.methodType(void.class, CallbackInfo.class);
        lookup.findVirtual(CelestialBodyMixin.class, "pt$sun", signature).invoke(owner, null);
        assertEquals(CelestialMark.SUN, CelestialMark.take());
        lookup.findVirtual(CelestialBodyMixin.class, "pt$moon", signature).invoke(owner, null);
        lookup.findVirtual(CelestialBodyMixin.class, "pt$flash", signature).invoke(owner, null);
        assertEquals(CelestialMark.NONE, CelestialMark.take());
    }

    @Test
    void spriteKindAndStrengthRemainIndependent() throws Throwable {
        var lookup = MethodHandles.privateLookupIn(BloomQuadMixin.class, MethodHandles.lookup());
        var bits = lookup.findStatic(BloomQuadMixin.class, "pt$spriteBits", MethodType.methodType(int.class, String.class));
        var cases = Map.of("lava_still", 0xc0, "torch", 0x40, "magma", 0x20, "furnace_front_on", 0x60,
                "sea_pickle", 0xa0, "amethyst_cluster", 0xa8, "lantern", 0x50, "white_candle_lit", 0xb8,
                "custom_candle_lit", 0, "stone", 0);
        for (var entry : cases.entrySet()) {
            assertEquals(entry.getValue().intValue(), (int) bits.invokeExact("block/" + entry.getKey()));
        }
    }
}
