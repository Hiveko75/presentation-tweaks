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
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.Identifier;

/**
 * The pipeline of the item mark draw (see {@link BloomItemGlow}). Made from the game's cut-out item pipeline: the
 * same vertex stage (the game's item shader, or a resource pack's version of it), vertex format and bindings, so
 * a face lands where the item's own draw put it. Its own: the fragment stage ({@code core/bloom_item_mark}), which
 * writes only the mark; a colour mask that lets only the alpha through; no blending; the depth test of the
 * original, but no depth write.
 */
public final class BloomItemPipeline extends RenderPipeline {
    private static final Identifier GAME_SHADER = Identifier.withDefaultNamespace("core/item");
    private static final Identifier MARK_SHADER = Identifier.fromNamespaceAndPath("presentation-tweaks", "core/bloom_item_mark");
    /** The two texture atlases item faces come from: block textures (0) and item textures (1). */
    public static final int ATLASES = 2;
    /** The mark draw types, by atlas and variant (and format where the pipeline names it). Render thread only. */
    private static final RenderType[] TYPES = new RenderType[2 * ATLASES * BloomItemGlow.VARIANTS];

    private BloomItemPipeline(RenderPipeline base, int variant, GpuFormat format) {
        super(base.getLocation().withSuffix("_pt_bloom_mark_" + variant + "_" + format.name().toLowerCase(java.util.Locale.ROOT)),
                shaders(base), base.getShaderDefines().withOverrides(defines(base, variant)), base.getBindGroupLayouts(),
                new ColorTargetState[]{new ColorTargetState(Optional.empty(), format, ColorTargetState.WRITE_ALPHA)},
                new DepthStencilState(base.getDepthStencilState().depthTest(), false), base.getPolygonMode(), base.isCull(),
                base.getVertexFormatBindings().toArray(VertexFormat[]::new), base.getPrimitiveTopology(),
                base.pushConstantSize(), base.getSortKey());
    }

    private static Map<ShaderType, Identifier> shaders(RenderPipeline base) {
        Map<ShaderType, Identifier> shaders = new EnumMap<>(ShaderType.class);
        shaders.putAll(base.getShaders());
        shaders.put(ShaderType.FRAGMENT, MARK_SHADER);
        return shaders;
    }

    private static ShaderDefines defines(RenderPipeline base, int variant) {
        String[] values = BloomItemGlow.defines(variant);
        var defines = ShaderDefines.builder().define("PT_BLOOM_ITEM").define("PT_BLOOM_ITEM_LOW", values[0])
                .define("PT_BLOOM_ITEM_HIGH", values[1]).define("PT_BLOOM_ITEM_GAIN", values[2]);
        if (variant >= 6) defines.define("PT_BLOOM_DARK");
        return defines.build();
    }

    /** Only a pipeline whose vertex stage is the item shader and that draws into one colour target with a depth test. */
    /**
     * Whether the mark pipeline can be drawn with right now, asked before each of its draws with the same key the
     * draw itself looks up. A pipeline that did not compile answers null here (the draw's own lookup would throw);
     * the mark draws then stop until the resources are loaded again.
     */
    public static boolean ready(RenderPipeline pipeline) {
        try {
            if (RenderSystem.getCompiledPipelineNullable(pipeline) != null) return true;
            BloomItemGlow.failed(new IllegalStateException("The bloom's item mark pipeline did not compile: " + pipeline.getLocation()));
        } catch (RuntimeException failure) {
            BloomItemGlow.failed(failure);
        }
        return false;
    }

    private static boolean eligible(RenderPipeline pipeline) {
        return pipeline != null && pipeline.getColorTargetStates().size() == 1
                && pipeline.getDepthStencilState() != null
                && GAME_SHADER.equals(pipeline.getShaders().get(ShaderType.VERTEX));
    }

    /**
     * Which atlas a face's own draw type uses: 0 for the two block-texture item sheets, 1 for the two item-texture
     * ones (solid and see-through each), -1 for any other draw type, whose faces get no mark.
     */
    public static int atlas(RenderType type) {
        if (type == Sheets.cutoutBlockItemSheet() || type == Sheets.translucentBlockItemSheet()) return 0;
        if (type == Sheets.cutoutItemSheet() || type == Sheets.translucentItemSheet()) return 1;
        return -1;
    }

    /** The mark draw type for an atlas and a variant, or null if it cannot be made here. */
    public static RenderType type(int atlas, int variant) {
        GpuFormat format = BloomPass.format();
        if (atlas < 0 || atlas >= ATLASES || variant < 0 || variant >= BloomItemGlow.VARIANTS
                || (format != GpuFormat.RGBA16_FLOAT && format != GpuFormat.RGBA32_FLOAT)) return null;
        // on this version the pipeline names the picture's format itself, as the terrain's variant does
        int slot = variant + atlas * BloomItemGlow.VARIANTS + (format == GpuFormat.RGBA32_FLOAT ? ATLASES * BloomItemGlow.VARIANTS : 0);
        if (TYPES[slot] == null) {
            RenderType sheet = atlas == 0 ? Sheets.cutoutBlockItemSheet() : Sheets.cutoutItemSheet();
            RenderPipeline pipeline = sheet.pipeline();
            if (!eligible(pipeline)) return null;
            RenderType type = RenderTypeAccessor.pt$create("pt_bloom_item_mark_" + slot, RenderSetup.builder(new BloomItemPipeline(pipeline, variant, format))
                    .withTexture("Sampler0", atlas == 0 ? TextureAtlas.LOCATION_BLOCKS : TextureAtlas.LOCATION_ITEMS)
                    .useLightmap().useOverlay().createRenderSetup());
            ((BloomMarkType) (Object) type).presentationTweaks$markOnly();
            TYPES[slot] = type;
        }
        return TYPES[slot];
    }
}
