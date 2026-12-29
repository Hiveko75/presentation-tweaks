package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import java.util.Optional;

/**
 * A particle pipeline of the game with shader defines that switch on the bloom's mark in {@code core/particle}
 * (added behind those defines by {@link BloomShaderSource}). Two kinds: the solid layer's, otherwise unchanged,
 * and the glow layer's, the see-through pipeline with a blend that adds colour and alpha. See {@link BloomParticles}.
 */
public final class BloomParticlePipeline extends RenderPipeline {
    /** Colour added to the picture, alpha added to the picture's: the mark goes on top of what is there. */
    private static final BlendFunction ADD = new BlendFunction(BlendFactor.ONE, BlendFactor.ONE, BlendFactor.ONE, BlendFactor.ONE);
    private final RenderPipeline base;
    private static final ParticleVariants<RenderPipeline> VARIANTS = new ParticleVariants<>(2);

    private BloomParticlePipeline(RenderPipeline base, boolean glow, boolean dark, GpuFormat format) {
        super(base.getLocation().withSuffix((glow ? "_pt_bloom_glow" : "_pt_bloom") + (dark ? "_dark_" : "_") + format.name().toLowerCase(java.util.Locale.ROOT)),
                base.getShaders(), base.getShaderDefines().withOverrides(MarkShaders.particle(glow, dark)), base.getBindGroupLayouts(),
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

    /**
     * The resources were loaded again. The variants themselves stay: a pipeline here only describes shaders, defines
     * and blending, the device compiles it anew, and AsyncParticles keeps every pipeline it was once given, so
     * making new ones at each reload would pile them up there. Only the test of each variant is done again.
     */
    public static void reloaded() {
        VARIANTS.reloaded();
    }

    /** Only the pipelines the shader patch was written for: the game's particle shader, one colour target. */
    private static boolean eligible(RenderPipeline base, boolean glow) {
        if (base.getColorTargetStates().size() != 1) return false;
        return MarkShaders.acceptsParticle(base.getColorTargetStates().getFirst(), base.getShaders(), glow);
    }

    /**
     * The pipeline to draw a particle layer with: the marking variant in a frame the bloom marks, otherwise the one
     * given. {@code glow}: the variant of the glow layer (given the game's see-through pipeline).
     */
    public static RenderPipeline select(RenderPipeline base, boolean glow) {
        if (base == null || !BloomParticles.on() || !RenderSystem.isOnRenderThread()) return base;
        try {
            boolean dark = BloomDark.test();
            GpuFormat format = BloomPass.format();
            if (format != GpuFormat.RGBA16_FLOAT && format != GpuFormat.RGBA32_FLOAT) return base;
            return VARIANTS.select(base, glow, dark, format == GpuFormat.RGBA32_FLOAT ? 1 : 0,
                    () -> eligible(base, glow) ? new BloomParticlePipeline(base, glow, dark, format) : null,
                    BloomParticlePipeline::compile);
        } catch (RuntimeException failure) {
            BloomParticles.failed(failure);
            return base;
        }
    }

    private static void compile(RenderPipeline variant) {
        if (RenderSystem.getCompiledPipelineNullable(variant) == null) {
            throw new IllegalStateException("The bloom's particle pipeline did not compile: " + variant.getLocation());
        }
    }
}
