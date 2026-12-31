package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import java.util.Optional;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.pipeline.variant.ParticleRenderPipelineVariant;

/**
 * A particle pipeline of the game with shader defines that switch on the bloom's mark in {@code core/particle}
 * (added behind those defines by {@link BloomShaderSource}). Two kinds: the solid layer's, otherwise unchanged,
 * and the glow layer's, the see-through pipeline with a blend that adds colour and alpha. See {@link BloomParticles}.
 */
public final class BloomParticlePipeline extends RenderPipeline {
    /** Colour added to the picture, alpha added to the picture's: the mark goes on top of what is there. */
    private static final BlendFunction ADD = new BlendFunction(BlendFactor.ONE, BlendFactor.ONE, BlendFactor.ONE, BlendFactor.ONE);
    private final RenderPipeline base;
    private static final ParticleVariants<RenderPipeline> VARIANTS = new ParticleVariants<>(1);
    /** For the last step of Improved Transparency, without and with "only in the dark". Kept like the others. */
    private static final RenderPipeline[] SEE_THROUGH = new RenderPipeline[2];

    private BloomParticlePipeline(RenderPipeline base, boolean glow, boolean dark) {
        super(base.getLocation().withSuffix((glow ? "_pt_bloom_glow" : "_pt_bloom") + (dark ? "_dark" : "")), base.getShaders(),
                base.getShaderDefines().withOverrides(MarkShaders.particle(glow, dark)), base.getBindGroupLayouts(),
                glow ? new ColorTargetState[]{new ColorTargetState(Optional.of(ADD), base.getColorTargetStates().getFirst().writeMask())}
                        : base.getColorTargetStates().toArray(ColorTargetState[]::new),
                base.getDepthStencilState(), base.getPolygonMode(), base.isCull(),
                base.getVertexFormatBindings().toArray(VertexFormat[]::new), base.getPrimitiveTopology(),
                base.pushConstantSize());
        this.base = base;
    }

    /**
     * The glow layer's mark for the last step of Improved Transparency, from the game's pipeline for the stage that
     * gathers the colours. The colours are drawn there, by the game's own pipeline; this adds only to the alpha.
     */
    private BloomParticlePipeline(RenderPipeline base, boolean dark) {
        super(base.getLocation().withSuffix("_pt_bloom_glow_oit" + (dark ? "_dark" : "")), base.getShaders(),
                SeeThroughMarks.defines(base.getShaderDefines().withOverrides(MarkShaders.particle(true, dark))),
                base.getBindGroupLayouts(),
                new ColorTargetState[]{new ColorTargetState(Optional.of(ADD), ColorTargetState.WRITE_ALPHA)},
                new DepthStencilState(base.getDepthStencilState().depthTest(), false), base.getPolygonMode(), base.isCull(),
                base.getVertexFormatBindings().toArray(VertexFormat[]::new), base.getPrimitiveTopology(),
                base.pushConstantSize());
        this.base = base;
    }

    /** Null if the game's pipeline for that stage is not the one this was written for. */
    static RenderPipeline seeThrough(boolean dark) {
        int slot = dark ? 1 : 0;
        if (SEE_THROUGH[slot] == null) {
            RenderPipeline base = RenderPipelines.particle(new RenderPipelines.ParticleParameters(
                    ParticleRenderPipelineVariant.TRANSLUCENT, OitStage.ACCUMULATE));
            if (!MarkShaders.particleShaders(base.getShaders()) || base.getColorTargetStates().size() != 1
                    || base.getDepthStencilState() == null) return null;
            SEE_THROUGH[slot] = new BloomParticlePipeline(base, dark);
        }
        return SEE_THROUGH[slot];
    }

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

    /**
     * The pipeline to draw a particle layer with: the marking variant in a frame the bloom marks, otherwise the one
     * given. {@code glow}: the variant of the glow layer (given the game's see-through pipeline).
     */
    public static RenderPipeline select(RenderPipeline base, boolean glow) {
        return ParticleVariants.guard(base, dark ->
            VARIANTS.select(base, glow, dark, 0,
                    () -> MarkShaders.acceptsParticle(base.getColorTargetStates(), base.getShaders(), glow)
                            ? new BloomParticlePipeline(base, glow, dark) : null,
                    BloomParticlePipeline::compile));
    }

    private static void compile(RenderPipeline variant) {
        if (RenderSystem.getCompiledPipelineNullable(variant, RenderPassLayouts.COLOR_DEPTH.subpass(0)) == null) {
            throw new IllegalStateException("The bloom's particle pipeline did not compile: " + variant.getLocation());
        }
    }
}
