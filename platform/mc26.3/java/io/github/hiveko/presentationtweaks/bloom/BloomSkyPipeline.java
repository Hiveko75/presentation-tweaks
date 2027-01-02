package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import java.util.EnumMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.resources.Identifier;

/**
 * The game's sun and moon pipeline with this mod's fragment shader, which writes the bloom's mark
 * (shaders/core/bloom_sky_light.fsh). Everything else is the original's: blend, vertex format, bindings.
 */
public final class BloomSkyPipeline extends RenderPipeline {
    private static final Identifier GAME_SHADER = Identifier.withDefaultNamespace("core/position_tex");
    private static final Identifier SHADER = Identifier.fromNamespaceAndPath("presentation-tweaks", "core/bloom_sky_light");
    private static final Map<RenderPipeline, RenderPipeline> VARIANTS_16 = new WeakHashMap<>();
    private static final Map<RenderPipeline, RenderPipeline> VARIANTS_32 = new WeakHashMap<>();
    private static final Map<RenderPipeline, RenderPipeline> SUN_VARIANTS_16 = new WeakHashMap<>();
    private static final Map<RenderPipeline, RenderPipeline> SUN_VARIANTS_32 = new WeakHashMap<>();
    /** The sun's variant: the same shader with a larger weight, so its halo reaches farther (Hiveko, 28 December). */
    private static final ShaderDefines SUN = ShaderDefines.builder().define("PT_SUN").build();

    private BloomSkyPipeline(RenderPipeline base, GpuFormat format, boolean sun) {
        super(base.getLocation().withSuffix((sun ? "_pt_bloom_sun_" : "_pt_bloom_") + format.name().toLowerCase(java.util.Locale.ROOT)), shaders(base),
                sun ? base.getShaderDefines().withOverrides(SUN) : base.getShaderDefines(), base.getBindGroupLayouts(),
                new ColorTargetState[]{new ColorTargetState(base.getColorTargetStates().getFirst().blendFunction(), format,
                        base.getColorTargetStates().getFirst().writeMask())},
                base.getDepthStencilState(), base.getPolygonMode(), base.isCull(),
                base.getVertexFormatBindings().toArray(VertexFormat[]::new), base.getPrimitiveTopology(),
                base.pushConstantSize(), base.getSortKey());
    }

    private static Map<ShaderType, Identifier> shaders(RenderPipeline base) {
        Map<ShaderType, Identifier> shaders = new EnumMap<>(ShaderType.class);
        shaders.putAll(base.getShaders());
        shaders.put(ShaderType.FRAGMENT, SHADER);
        return shaders;
    }

    /**
     * The pipeline to draw the sun or the moon with. The marking one only in a frame the bloom marks, with the
     * switch on, and only for the pipeline this shader was written for: the game's own fragment shader, one colour
     * target, and the blend that replaces the picture's alpha with the drawn one. Anything else (another mod's sun)
     * is drawn as it is.
     */
    public static RenderPipeline select(RenderPipeline base) {
        return select(base, false);
    }

    /** As above; {@code sun} asks for the sun's variant, whose halo is larger. */
    public static RenderPipeline select(RenderPipeline base, boolean sun) {
        if (!BloomPass.marking() || BloomPass.skyFailure() || !BloomSettings.sunAndMoon() || base == null) return base;
        return variant(base, BloomPass.format(), sun);
    }

    /** The same cached variant, also available before marking starts. The moon's. */
    static RenderPipeline variant(RenderPipeline base, GpuFormat format) {
        return variant(base, format, false);
    }

    /** The same, for the moon's variant or the sun's. */
    static RenderPipeline variant(RenderPipeline base, GpuFormat format, boolean sun) {
        if (format != GpuFormat.RGBA16_FLOAT && format != GpuFormat.RGBA32_FLOAT) return base;
        if (base.getColorTargetStates().size() != 1) return base;
        ColorTargetState state = base.getColorTargetStates().getFirst();
        if (!state.writeAlpha() || !state.blendFunction().map(BlendFunction.OVERLAY::equals).orElse(false)) return base;
        if (!GAME_SHADER.equals(base.getShaders().get(ShaderType.FRAGMENT))) return base;
        boolean wide = format == GpuFormat.RGBA32_FLOAT;
        return (sun ? (wide ? SUN_VARIANTS_32 : SUN_VARIANTS_16) : (wide ? VARIANTS_32 : VARIANTS_16))
                .computeIfAbsent(base, p -> new BloomSkyPipeline(p, format, sun));
    }
}
