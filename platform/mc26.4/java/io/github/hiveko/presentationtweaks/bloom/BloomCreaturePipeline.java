package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.ShaderType;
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
 * no blending; the depth test of the original, but no depth write; both sides of a face. Two pipelines, without
 * and with "only in the dark", and one draw type per glow texture for each.
 */
public final class BloomCreaturePipeline extends RenderPipeline {
    private static final Identifier GAME_SHADER = Identifier.withDefaultNamespace("core/entity");
    private static final Identifier MARK_SHADER = Identifier.fromNamespaceAndPath("presentation-tweaks", "core/bloom_creature_mark");
    private static final BloomCreaturePipeline[] PIPELINES = new BloomCreaturePipeline[2];
    /** The mark draw types by glow texture, without (0) and with (1) "only in the dark". Render thread only. */
    private static final Map<Identifier, RenderType> PLAIN = new HashMap<>(), DARK = new HashMap<>();

    private BloomCreaturePipeline(RenderPipeline base, boolean dark) {
        super(base.getLocation().withSuffix(dark ? "_pt_bloom_creature_mark_dark" : "_pt_bloom_creature_mark"), shaders(base),
                base.getShaderDefines().withOverrides(defines(dark)), base.getBindGroupLayouts(),
                new ColorTargetState[]{new ColorTargetState(Optional.empty(), ColorTargetState.WRITE_ALPHA)},
                new DepthStencilState(base.getDepthStencilState().depthTest(), false), base.getPolygonMode(), false,
                base.getVertexFormatBindings().toArray(VertexFormat[]::new), base.getPrimitiveTopology(),
                base.pushConstantSize());
    }

    private static Map<ShaderType, Identifier> shaders(RenderPipeline base) {
        Map<ShaderType, Identifier> shaders = new EnumMap<>(ShaderType.class);
        shaders.putAll(base.getShaders());
        shaders.put(ShaderType.FRAGMENT, MARK_SHADER);
        return shaders;
    }

    private static ShaderDefines defines(boolean dark) {
        var defines = ShaderDefines.builder().define("PT_BLOOM_CREATURE");
        if (dark) defines.define("PT_BLOOM_DARK");
        return defines.build();
    }

    /**
     * Whether the mark pipeline can be drawn with right now, asked before each of its draws with the same key the
     * draw itself looks up. A pipeline that did not compile answers null here (the draw's own lookup would throw);
     * the mark draws then stop until the resources are loaded again.
     */
    public static boolean ready(RenderPipeline pipeline, RenderPassLayout.Subpass subpass) {
        try {
            if (RenderSystem.getCompiledPipelineNullable(pipeline, subpass) != null) return true;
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

    /** New draw types for the textures after the resources were loaded again. The two pipelines stay. */
    public static void reset() {
        PLAIN.clear();
        DARK.clear();
    }

    /** The mark draw type for a glow texture, or null if it cannot be made here. */
    public static RenderType type(Identifier texture, boolean dark) {
        Map<Identifier, RenderType> types = dark ? DARK : PLAIN;
        RenderType type = types.get(texture);
        if (type == null) {
            int slot = dark ? 1 : 0;
            if (PIPELINES[slot] == null) {
                RenderPipeline base = ((RenderTypeAccessor) RenderTypes.entityCutout(texture)).pt$nonOitPipeline();
                if (!eligible(base)) return null;
                PIPELINES[slot] = new BloomCreaturePipeline(base, dark);
            }
            type = RenderTypeAccessor.pt$create("pt_bloom_creature_mark_" + slot, RenderSetup.nonOitBuilder(PIPELINES[slot])
                    .withTexture("Sampler0", texture).useLightmap().useOverlay().createRenderSetup());
            ((BloomMarkType) (Object) type).presentationTweaks$markOnly();
            types.put(texture, type);
        }
        return type;
    }
}
