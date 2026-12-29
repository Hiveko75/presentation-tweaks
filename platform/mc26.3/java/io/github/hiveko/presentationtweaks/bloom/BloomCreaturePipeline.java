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
 * no blending; the depth test of the original, but no depth write; both sides of a face. On this version the
 * pipeline names the picture's format itself, as the terrain's variant does: one pipeline per format, without and
 * with "only in the dark", and one draw type per glow texture for each.
 */
public final class BloomCreaturePipeline extends RenderPipeline {
    private static final Identifier GAME_SHADER = Identifier.withDefaultNamespace("core/entity");
    private static final Identifier MARK_SHADER = Identifier.fromNamespaceAndPath("presentation-tweaks", "core/bloom_creature_mark");
    /** By format (16-bit, then 32-bit) and "only in the dark" (without, then with). Render thread only. */
    private static final BloomCreaturePipeline[] PIPELINES = new BloomCreaturePipeline[4];
    @SuppressWarnings("unchecked")
    private static final Map<Identifier, RenderType>[] TYPES = new Map[] {new HashMap<>(), new HashMap<>(), new HashMap<>(), new HashMap<>()};

    private BloomCreaturePipeline(RenderPipeline base, boolean dark, GpuFormat format) {
        super(base.getLocation().withSuffix((dark ? "_pt_bloom_creature_mark_dark_" : "_pt_bloom_creature_mark_") + format.name().toLowerCase(java.util.Locale.ROOT)),
                shaders(base), base.getShaderDefines().withOverrides(defines(dark)), base.getBindGroupLayouts(),
                new ColorTargetState[]{new ColorTargetState(Optional.empty(), format, ColorTargetState.WRITE_ALPHA)},
                new DepthStencilState(base.getDepthStencilState().depthTest(), false), base.getPolygonMode(), false,
                base.getVertexFormatBindings().toArray(VertexFormat[]::new), base.getPrimitiveTopology(),
                base.pushConstantSize(), base.getSortKey());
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
        for (Map<Identifier, RenderType> types : TYPES) types.clear();
    }

    /** The mark draw type for a glow texture, or null if it cannot be made here. */
    public static RenderType type(Identifier texture, boolean dark) {
        GpuFormat format = BloomPass.format();
        if (format != GpuFormat.RGBA16_FLOAT && format != GpuFormat.RGBA32_FLOAT) return null;
        int slot = (dark ? 1 : 0) + (format == GpuFormat.RGBA32_FLOAT ? 2 : 0);
        RenderType type = TYPES[slot].get(texture);
        if (type == null) {
            if (PIPELINES[slot] == null) {
                RenderPipeline base = RenderTypes.entityCutout(texture).pipeline();
                if (!eligible(base)) return null;
                PIPELINES[slot] = new BloomCreaturePipeline(base, dark, format);
            }
            type = RenderTypeAccessor.pt$create("pt_bloom_creature_mark_" + slot, RenderSetup.builder(PIPELINES[slot])
                    .withTexture("Sampler0", texture).useLightmap().useOverlay().createRenderSetup());
            ((BloomMarkType) (Object) type).presentationTweaks$markOnly();
            TYPES[slot].put(texture, type);
        }
        return type;
    }
}
