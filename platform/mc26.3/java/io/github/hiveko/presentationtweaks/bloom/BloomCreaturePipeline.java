package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import io.github.hiveko.presentationtweaks.mixin.bloom.RenderTypeAccessor;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

/**
 * The pipeline of the creature mark draw (see {@link BloomCreatureGlow}). Made from the game's cut-out creature
 * pipeline: the same vertex stage (the game's creature shader, or a resource pack's version of it), vertex format
 * and bindings, so a part lands where the creature's own draw put it. Its own: the fragment stage
 * ({@code core/bloom_creature_mark}), which writes only the mark; a colour mask that lets only the alpha through;
 * no blending; the depth test of the original, but no depth write. Which faces are left out and below which texture
 * alpha nothing is drawn follow the glowing layer's own pipeline (the eyes layer leaves out back faces, the other
 * emissive layer does not; the eyes layer has an alpha limit on 26.4 and none on 26.3), so the mark covers what
 * the layer covers. For a resource pack's texture the other mod's usual draw is taken: both sides, limit 0.1.
 * On this version the pipeline names the picture's format itself, as the terrain's variant does: one pipeline for
 * each format and set of these rules that comes up, without and with "only in the dark", and one draw type per glow
 * texture for each.
 */
public final class BloomCreaturePipeline extends RenderPipeline {
    private static final Identifier GAME_SHADER = Identifier.withDefaultNamespace("core/entity");
    private static final Identifier MARK_SHADER = Identifier.fromNamespaceAndPath("presentation-tweaks", "core/bloom_creature_mark");
    /** The pipelines by their rules, and the mark draw types of each by glow texture. Render thread only. */
    private static final Map<Rules, BloomCreaturePipeline> PIPELINES = new HashMap<>();
    private static final Map<Rules, Map<Identifier, RenderType>> TYPES = new HashMap<>();

    /** What one mark pipeline is made for. {@code cutout} is the texture alpha below which nothing is drawn, as the shader text of the source has it, or "". */
    private record Rules(boolean dark, boolean cull, String cutout, GpuFormat format) {
        String suffix() {
            String name = "_pt_bloom_creature_mark" + (this.dark ? "_dark" : "") + (this.cull ? "_cull" : "");
            if (!this.cutout.isEmpty()) name += "_cutout_" + this.cutout.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]", "_");
            return name + "_" + this.format.name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** A resource pack's glow texture: Entity Texture Features draws it with the game's translucent creature draw (alpha limit 0.1, both sides) in the packs' setting. */
    private static final String PACK_CUTOUT = "0.1";

    /** The rules for a mark that follows {@code source}, the glowing layer's own draw type, or null for a pack's texture. Null if they cannot be read. */
    private static Rules rules(boolean dark, RenderType source, GpuFormat format) {
        if (source == null) return new Rules(dark, false, PACK_CUTOUT, format);
        RenderPipeline from = source.pipeline();
        if (from == null) return null;
        // Only the two cases the game's glowing layers have: no limit, or 0.1 (however it is spelled). Anything
        // else gets no mark, so the pipelines stay a handful whatever other mods name.
        String cutout = from.getShaderDefines().values().get("ALPHA_CUTOUT");
        if (cutout == null) cutout = "";
        else {
            try {
                // written so that "NaN" does not pass
                if (!(Math.abs(Float.parseFloat(cutout) - 0.1F) <= 1.0e-6F)) return null;
            } catch (NumberFormatException notANumber) {
                return null;
            }
            cutout = PACK_CUTOUT;
        }
        return new Rules(dark, from.isCull(), cutout, format);
    }

    private BloomCreaturePipeline(RenderPipeline base, Rules rules) {
        super(base.getLocation().withSuffix(rules.suffix()),
                shaders(base), base.getShaderDefines().withOverrides(defines(rules)), base.getBindGroupLayouts(),
                new ColorTargetState[]{new ColorTargetState(Optional.empty(), rules.format(), ColorTargetState.WRITE_ALPHA)},
                new DepthStencilState(base.getDepthStencilState().depthTest(), false), base.getPolygonMode(), rules.cull(),
                base.getVertexFormatBindings().toArray(VertexFormat[]::new), base.getPrimitiveTopology(),
                base.pushConstantSize(), base.getSortKey());
    }

    private static Map<ShaderType, Identifier> shaders(RenderPipeline base) {
        Map<ShaderType, Identifier> shaders = new EnumMap<>(ShaderType.class);
        shaders.putAll(base.getShaders());
        shaders.put(ShaderType.FRAGMENT, MARK_SHADER);
        return shaders;
    }

    private static ShaderDefines defines(Rules rules) {
        var defines = ShaderDefines.builder().define("PT_BLOOM_CREATURE");
        if (rules.dark()) defines.define("PT_BLOOM_DARK");
        if (!rules.cutout().isEmpty()) defines.define("PT_SOURCE_CUTOUT", rules.cutout());
        return defines.build();
    }

    /**
     * Whether the mark pipeline can be drawn with right now, asked before each of its draws with the same key the
     * draw itself looks up. A pipeline that did not compile answers null here (the draw's own lookup would throw);
     * the mark draws then stop until the resources are loaded again.
     */
    public static boolean ready(RenderPipeline pipeline) {
        try {
            if (RenderSystem.getCompiledPipelineNullable(pipeline) != null) return true;
            BloomCreatureGlow.failed(new IllegalStateException("The bloom's creature mark pipeline did not compile: " + pipeline.getLocation()));
        } catch (RuntimeException failure) {
            BloomCreatureGlow.failed(failure);
        }
        return false;
    }

    /**
     * Only a pipeline whose vertex stage is the creature shader, that hands the light map's colour on (not one of
     * the game's emissive kinds) and that draws into one colour target with a depth test.
     */
    private static boolean eligible(RenderPipeline pipeline) {
        return pipeline != null && pipeline.getColorTargetStates().size() == 1
                && pipeline.getDepthStencilState() != null
                && GAME_SHADER.equals(pipeline.getShaders().get(ShaderType.VERTEX))
                && !pipeline.getShaderDefines().flags().contains("EMISSIVE");
    }

    /** New draw types for the textures after the resources were loaded again. The pipelines stay. */
    public static void reset() {
        TYPES.clear();
    }

    /**
     * The mark draw type for a glow texture, or null if it cannot be made here. {@code source} is the glowing
     * layer's own draw type, which the mark follows, or null for a resource pack's texture.
     */
    public static RenderType type(Identifier texture, boolean dark, RenderType source) {
        GpuFormat format = BloomPass.format();
        if (format != GpuFormat.RGBA16_FLOAT && format != GpuFormat.RGBA32_FLOAT) return null;
        Rules rules = rules(dark, source, format);
        if (rules == null) return null;
        Map<Identifier, RenderType> types = TYPES.computeIfAbsent(rules, made -> new HashMap<>());
        RenderType type = types.get(texture);
        if (type == null) {
            BloomCreaturePipeline pipeline = PIPELINES.get(rules);
            if (pipeline == null) {
                RenderPipeline base = RenderTypes.entityCutout(texture).pipeline();
                if (!eligible(base)) return null;
                pipeline = new BloomCreaturePipeline(base, rules);
                PIPELINES.put(rules, pipeline);
            }
            type = RenderTypeAccessor.pt$create("pt_bloom_creature_mark", RenderSetup.builder(pipeline)
                    .withTexture("Sampler0", texture).useLightmap().useOverlay().createRenderSetup());
            ((BloomMarkType) (Object) type).presentationTweaks$markOnly();
            types.put(texture, type);
        }
        return type;
    }
}
