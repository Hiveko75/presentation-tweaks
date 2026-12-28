package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.resources.Identifier;

/**
 * A particle pipeline of the game with shader defines that switch on the bloom's mark in {@code core/particle}
 * (added behind those defines by {@link BloomShaderSource}). Two kinds: the solid layer's, otherwise unchanged,
 * and the glow layer's, the see-through pipeline with a blend that adds colour and alpha. See {@link BloomParticles}.
 */
public final class BloomParticlePipeline extends RenderPipeline {
    private static final Identifier GAME_SHADER = Identifier.withDefaultNamespace("core/particle");
    /** Colour added to the picture, alpha added to the picture's: the mark goes on top of what is there. */
    private static final BlendFunction ADD = new BlendFunction(BlendFactor.ONE, BlendFactor.ONE, BlendFactor.ONE, BlendFactor.ONE);
    /** By kind and "only in the dark" (and format where the pipeline names it). Render thread only. */
    private final RenderPipeline base;
    @SuppressWarnings("unchecked")
    private static final Map<RenderPipeline, RenderPipeline>[] VARIANTS = new Map[8];
    static {
        for (int i = 0; i < VARIANTS.length; i++) VARIANTS[i] = new IdentityHashMap<>();
    }
    /** The variants that compiled since the resources were last loaded. Render thread only, like the maps. */
    private static final java.util.Set<RenderPipeline> CHECKED = java.util.Collections.newSetFromMap(new IdentityHashMap<>());

    private BloomParticlePipeline(RenderPipeline base, boolean glow, boolean dark, GpuFormat format) {
        super(base.getLocation().withSuffix((glow ? "_pt_bloom_glow" : "_pt_bloom") + (dark ? "_dark_" : "_") + format.name().toLowerCase(java.util.Locale.ROOT)),
                base.getShaders(), base.getShaderDefines().withOverrides(defines(glow, dark)), base.getBindGroupLayouts(),
                new ColorTargetState[]{new ColorTargetState(glow ? Optional.of(ADD) : base.getColorTargetStates().getFirst().blendFunction(),
                        format, base.getColorTargetStates().getFirst().writeMask())},
                base.getDepthStencilState(), base.getPolygonMode(), base.isCull(),
                base.getVertexFormatBindings().toArray(VertexFormat[]::new), base.getPrimitiveTopology(),
                base.pushConstantSize(), base.getSortKey());
        this.base = base;
    }

    /** A copy of a pipeline that differs only in its name. Used as a key, never drawn (see BloomParticleLayer). */
    private BloomParticlePipeline(RenderPipeline base) {
        super(base.getLocation().withSuffix("_pt_bloom_glow_key"), base.getShaders(), base.getShaderDefines(),
                base.getBindGroupLayouts(), base.getColorTargetStates().toArray(ColorTargetState[]::new),
                base.getDepthStencilState(), base.getPolygonMode(), base.isCull(),
                base.getVertexFormatBindings().toArray(VertexFormat[]::new), base.getPrimitiveTopology(),
                base.pushConstantSize(), base.getSortKey());
        this.base = base;
    }

    static RenderPipeline key(RenderPipeline base) { return new BloomParticlePipeline(base); }

    /** The game's pipeline this one was made from: what the layer is drawn with if this one cannot be compiled. */
    public RenderPipeline base() { return base; }

    /** The resources were loaded again: every variant is made and tried anew. Render thread. */
    /**
     * The resources were loaded again. The variants themselves stay: a pipeline here only describes shaders, defines
     * and blending, the device compiles it anew, and AsyncParticles keeps every pipeline it was once given, so
     * making new ones at each reload would pile them up there. Only the test of each variant is done again.
     */
    public static void reloaded() {
        CHECKED.clear();
    }

    private static ShaderDefines defines(boolean glow, boolean dark) {
        var defines = ShaderDefines.builder().define("PT_BLOOM_PARTICLE");
        if (glow) defines.define("PT_BLOOM_PARTICLE_ADD");
        if (dark) defines.define("PT_BLOOM_DARK");
        return defines.build();
    }

    /** Only the pipelines the shader patch was written for: the game's particle shader, one colour target. */
    private static boolean eligible(RenderPipeline base, boolean glow) {
        if (base.getColorTargetStates().size() != 1) return false;
        ColorTargetState state = base.getColorTargetStates().getFirst();
        return state.writeAlpha() && GAME_SHADER.equals(base.getShaders().get(ShaderType.FRAGMENT))
                && GAME_SHADER.equals(base.getShaders().get(ShaderType.VERTEX))
                && (glow ? state.blendFunction().map(BlendFunction.TRANSLUCENT::equals).orElse(false)
                         : state.blendFunction().isEmpty());
    }

    /**
     * The pipeline to draw a particle layer with: the marking variant in a frame the bloom marks, otherwise the one
     * given. {@code glow}: the variant of the glow layer (given the game's see-through pipeline).
     */
    public static RenderPipeline select(RenderPipeline base, boolean glow) {
        if (base == null || !BloomParticles.on() || !RenderSystem.isOnRenderThread()) return base;
        try {
            boolean dark = BloomSettings.onlyInTheDark();
            int slot = (glow ? 2 : 0) + (dark ? 1 : 0);
            GpuFormat format = BloomPass.format();
            if (format != GpuFormat.RGBA16_FLOAT && format != GpuFormat.RGBA32_FLOAT) return base;
            slot += format == GpuFormat.RGBA32_FLOAT ? 4 : 0;
            RenderPipeline variant = VARIANTS[slot].get(base);
            if (variant == null) {
                if (!eligible(base, glow)) return base;
                variant = new BloomParticlePipeline(base, glow, dark, format);
                VARIANTS[slot].put(base, variant);
            }
            if (!CHECKED.contains(variant)) {
                // compiled once here, guarded, as a test of the shader: a variant that does not compile is never handed
                // out. The draw looks up its own key (and AsyncParticles its own copy); see BloomParticleDrawMixin
                if (RenderSystem.getCompiledPipelineNullable(variant) == null) throw new IllegalStateException("The bloom's particle pipeline did not compile: " + variant.getLocation());
                CHECKED.add(variant);
            }
            return variant;
        } catch (RuntimeException failure) {
            BloomParticles.failed(failure);
            return base;
        }
    }
}
