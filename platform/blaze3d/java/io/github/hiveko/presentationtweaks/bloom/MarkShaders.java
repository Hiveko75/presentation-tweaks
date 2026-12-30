package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import java.util.Locale;
import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.resources.Identifier;

/** Shader inputs of the bloom's pipelines on Minecraft 1.21.11 to 26.2. The same rules as on 26.3. */
final class MarkShaders {
    private static final Identifier PARTICLE = Identifier.withDefaultNamespace("core/particle");
    static final String PACK_CUTOUT = "0.1";
    // Keep frame keys outside the item cache.
    static final int FRAME = BloomItemGlow.VARIANTS;
    static final int FRAME_DARK = FRAME + 1;

    private MarkShaders() {}

    record Rules(boolean dark, boolean cull, String cutout, WorldFormat format) {
        String suffix() {
            String name = "_pt_bloom_creature_mark" + (this.dark ? "_dark" : "") + (this.cull ? "_cull" : "");
            return this.cutout.isEmpty() ? name : name + "_cutout_" + this.cutout.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "_");
        }
    }

    static String cutout(String value) {
        if (value == null) return "";
        try {
            return Math.abs(Float.parseFloat(value) - 0.1F) <= 1.0e-6F ? PACK_CUTOUT : null;
        } catch (NumberFormatException invalid) {
            return null;
        }
    }

    static ShaderDefines item(int variant) {
        if (variant == FRAME || variant == FRAME_DARK) {
            var frame = ShaderDefines.builder().define("PT_BLOOM_FRAME").define("PT_BLOOM_ITEM_GAIN", "0.5");
            if (variant == FRAME_DARK) frame.define("PT_BLOOM_DARK");
            return frame.build();
        }
        String[] values = BloomItemGlow.defines(variant);
        var defines = ShaderDefines.builder().define("PT_BLOOM_ITEM").define("PT_BLOOM_ITEM_LOW", values[0])
                .define("PT_BLOOM_ITEM_HIGH", values[1]).define("PT_BLOOM_ITEM_GAIN", values[2]);
        if (variant >= 6) defines.define("PT_BLOOM_DARK");
        return defines.build();
    }

    static ShaderDefines creature(Rules rules) {
        var defines = ShaderDefines.builder().define("PT_BLOOM_CREATURE");
        if (rules.dark()) defines.define("PT_BLOOM_DARK");
        if (!rules.cutout().isEmpty()) defines.define("PT_SOURCE_CUTOUT", rules.cutout());
        return defines.build();
    }

    static ShaderDefines particle(boolean glow, boolean dark) {
        var defines = ShaderDefines.builder().define("PT_BLOOM_PARTICLE");
        if (glow) defines.define("PT_BLOOM_PARTICLE_ADD");
        if (dark) defines.define("PT_BLOOM_DARK");
        return defines.build();
    }

    static boolean acceptsParticle(RenderPipeline base, boolean glow) {
        if (!PipelineCopy.writesAlpha(base) || !PARTICLE.equals(base.getFragmentShader()) || !PARTICLE.equals(base.getVertexShader())) return false;
        var blend = PipelineCopy.blend(base);
        return glow ? blend.map(BlendFunction.TRANSLUCENT::equals).orElse(false) : blend.isEmpty();
    }
}
