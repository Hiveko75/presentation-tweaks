package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import com.mojang.renderpearl.api.pipeline.ShaderType;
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
    private static final Map<RenderPipeline, RenderPipeline> VARIANTS = new WeakHashMap<>();
    private static final Map<RenderPipeline, RenderPipeline> SUN_VARIANTS = new WeakHashMap<>();
    /** The sun's variant: the same shader with a larger weight, so its halo reaches farther (Hiveko, 28 December). */
    private static final ShaderDefines SUN = ShaderDefines.builder().define("PT_SUN").build();

    private BloomSkyPipeline(RenderPipeline base, boolean sun) {
        super(base.getLocation().withSuffix(sun ? "_pt_bloom_sun" : "_pt_bloom"), shaders(base),
                sun ? base.getShaderDefines().withOverrides(SUN) : base.getShaderDefines(),
                base.getBindGroupLayouts(), base.getColorTargetStates().toArray(ColorTargetState[]::new),
                base.getDepthStencilState(), base.getPolygonMode(), base.isCull(),
                base.getVertexFormatBindings().toArray(VertexFormat[]::new), base.getPrimitiveTopology(),
                base.pushConstantSize());
    }

    private static Map<ShaderType, Identifier> shaders(RenderPipeline base) {
        Map<ShaderType, Identifier> shaders = new EnumMap<>(ShaderType.class);
        shaders.putAll(base.getShaders());
        shaders.put(ShaderType.FRAGMENT, SHADER);
        return shaders;
    }

    /**
     * The mark is a negative alpha, and the colour is divided by it. Only a high-precision picture keeps both. On
     * this version the sky is drawn either straight into the main picture or into a picture of its own that is
     * copied over later; cbbg makes both high precision, and this asks the pass that is drawn into.
     */
    private static boolean highPrecision(RenderPassLayout.Subpass subpass) {
        if (subpass == null || subpass.colorAttachments().size() != 1) return false;
        int index = subpass.colorAttachments().getByte(0);
        var formats = subpass.renderPassLayout().attachmentFormats();
        if (index < 0 || index >= formats.size()) return false;
        GpuFormat format = formats.get(index);
        return format == GpuFormat.RGBA16_FLOAT || format == GpuFormat.RGBA32_FLOAT;
    }

    /**
     * The pipeline to draw the sun or the moon with. The marking one only in a frame the bloom marks, with the
     * switch on, and only for the pipeline this shader was written for: the game's own fragment shader, one colour
     * target, and the blend that replaces the picture's alpha with the drawn one. Anything else (another mod's sun)
     * is drawn as it is.
     */
    public static RenderPipeline select(RenderPipeline base, RenderPassLayout.Subpass subpass) {
        return select(base, subpass, false);
    }

    /** As above; {@code sun} asks for the sun's variant, whose halo is larger. */
    public static RenderPipeline select(RenderPipeline base, RenderPassLayout.Subpass subpass, boolean sun) {
        if (!BloomPass.marking() || BloomPass.skyFailure() || !BloomSettings.sunAndMoon() || base == null) return base;
        if (!highPrecision(subpass)) return base;
        return variant(base, sun);
    }

    /** The caller supplies the float layout when compiling this cached variant. The moon's. */
    static RenderPipeline variant(RenderPipeline base) {
        return variant(base, false);
    }

    /** The same, for the moon's variant or the sun's. */
    static RenderPipeline variant(RenderPipeline base, boolean sun) {
        if (base.getColorTargetStates().size() != 1) return base;
        ColorTargetState state = base.getColorTargetStates().getFirst();
        if (!state.writeAlpha() || !state.blendFunction().map(BlendFunction.OVERLAY::equals).orElse(false)) return base;
        if (!GAME_SHADER.equals(base.getShaders().get(ShaderType.FRAGMENT))) return base;
        return (sun ? SUN_VARIANTS : VARIANTS).computeIfAbsent(base, p -> new BloomSkyPipeline(p, sun));
    }
}
