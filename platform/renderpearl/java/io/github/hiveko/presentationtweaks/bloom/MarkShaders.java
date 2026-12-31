package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

/** Shader inputs shared by both RenderPearl pipeline layouts. */
final class MarkShaders {
    private static final Identifier PARTICLE = Identifier.withDefaultNamespace("core/particle");
    static final String PACK_CUTOUT = "0.1";
    // Keep frame keys outside the item cache. Held weak items still need their texture thresholds.
    static final int FRAME = BloomItemGlow.VARIANTS;
    static final int FRAME_DARK = FRAME + 1;

    private MarkShaders() {}

    record Rules(boolean dark, boolean cull, String cutout, GpuFormat format) {
        String suffix() {
            String name = "_pt_bloom_creature_mark" + (this.dark ? "_dark" : "") + (this.cull ? "_cull" : "");
            if (!this.cutout.isEmpty()) name += "_cutout_" + this.cutout.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]", "_");
            return this.format == null ? name : name + "_" + this.format.name().toLowerCase(java.util.Locale.ROOT);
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

    static Map<ShaderType, Identifier> shaders(Map<ShaderType, Identifier> base, Identifier fragment) {
        Map<ShaderType, Identifier> shaders = new EnumMap<>(ShaderType.class);
        shaders.putAll(base);
        shaders.put(ShaderType.FRAGMENT, fragment);
        return shaders;
    }

    static ShaderDefines item(int variant) {
        if (variant == FRAME || variant == FRAME_DARK) {
            var frame = ShaderDefines.builder().define("PT_BLOOM_FRAME")
                    .define("PT_BLOOM_ITEM_GAIN", "0.5");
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

    static int atlas(RenderType type) {
        if (type == Sheets.cutoutBlockItemSheet() || type == Sheets.translucentBlockItemSheet()) return 0;
        if (type == Sheets.cutoutItemSheet() || type == Sheets.translucentItemSheet()) return 1;
        return -1;
    }

    static ShaderDefines particle(boolean glow, boolean dark) {
        var defines = ShaderDefines.builder().define("PT_BLOOM_PARTICLE");
        if (glow) defines.define("PT_BLOOM_PARTICLE_ADD");
        if (dark) defines.define("PT_BLOOM_DARK");
        return defines.build();
    }

    static boolean particleShaders(Map<ShaderType, Identifier> shaders) {
        return PARTICLE.equals(shaders.get(ShaderType.FRAGMENT)) && PARTICLE.equals(shaders.get(ShaderType.VERTEX));
    }

    static boolean acceptsParticle(java.util.List<ColorTargetState> targets, Map<ShaderType, Identifier> shaders, boolean glow) {
        if (targets.size() != 1) return false;
        ColorTargetState state = targets.getFirst();
        return state.writeAlpha() && particleShaders(shaders)
                && (glow ? state.blendFunction().map(BlendFunction.TRANSLUCENT::equals).orElse(false)
                         : state.blendFunction().isEmpty());
    }
}
