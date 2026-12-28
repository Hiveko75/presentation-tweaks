package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import io.github.hiveko.presentationtweaks.mixin.bloom.RenderTypeAccessor;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.Identifier;

/**
 * The game's cut-out item pipeline with shader defines that switch on the bloom's mark in {@code core/item}
 * (the code is added behind those defines by {@link BloomShaderSource}; without them the shader is the game's).
 * Everything else is the original's: shaders, blend, depth, vertex format, bindings.
 */
public final class BloomItemPipeline extends RenderPipeline {
    private static final Identifier GAME_SHADER = Identifier.withDefaultNamespace("core/item");
    /** Per original draw type, its marking copies by variant. Render thread only. */
    private static final Map<RenderType, RenderType[]> TYPES = new IdentityHashMap<>();
    private final RenderPipeline base;

    private BloomItemPipeline(RenderPipeline base, int variant) {
        super(base.getLocation().withSuffix("_pt_bloom_" + variant), base.getShaders(),
                base.getShaderDefines().withOverrides(defines(variant)), base.getBindGroupLayouts(),
                base.getColorTargetStates().toArray(ColorTargetState[]::new),
                base.getDepthStencilState(), base.getPolygonMode(), base.isCull(),
                base.getVertexFormatBindings().toArray(VertexFormat[]::new), base.getPrimitiveTopology(),
                base.pushConstantSize());
        this.base = base;
    }

    /** The game's pipeline this one was made from: what an item is drawn with if this one cannot be compiled. */
    public RenderPipeline base() { return base; }

    private static ShaderDefines defines(int variant) {
        String[] values = BloomItemGlow.defines(variant);
        var defines = ShaderDefines.builder().define("PT_BLOOM_ITEM").define("PT_BLOOM_ITEM_LOW", values[0])
                .define("PT_BLOOM_ITEM_HIGH", values[1]).define("PT_BLOOM_ITEM_GAIN", values[2]);
        if (variant >= 6) defines.define("PT_BLOOM_DARK");
        return defines.build();
    }

    /** Only the pipeline the shader patch was written for: the game's item shader, one colour target, no blend. */
    private static boolean eligible(RenderPipeline pipeline) {
        if (pipeline == null || pipeline.getColorTargetStates().size() != 1) return false;
        ColorTargetState state = pipeline.getColorTargetStates().getFirst();
        return state.writeAlpha() && state.blendFunction().isEmpty()
                && GAME_SHADER.equals(pipeline.getShaders().get(ShaderType.FRAGMENT))
                && GAME_SHADER.equals(pipeline.getShaders().get(ShaderType.VERTEX));
    }

    /**
     * The marking copy of one of the game's two cut-out item draw types (block textures, item textures), or null
     * for any other draw type.
     */
    public static RenderType type(RenderType base, int variant) {
        Identifier atlas = base == Sheets.cutoutBlockItemSheet() ? TextureAtlas.LOCATION_BLOCKS
                : base == Sheets.cutoutItemSheet() ? TextureAtlas.LOCATION_ITEMS : null;
        if (atlas == null || variant < 0 || variant >= BloomItemGlow.VARIANTS) return null;
        RenderType[] types = TYPES.computeIfAbsent(base, b -> new RenderType[BloomItemGlow.VARIANTS]);
        if (types[variant] == null) {
            RenderPipeline pipeline = ((RenderTypeAccessor) base).pt$nonOitPipeline();
            if (!eligible(pipeline)) return null;
            types[variant] = RenderTypeAccessor.pt$create("pt_bloom_item_" + variant, RenderSetup.nonOitBuilder(new BloomItemPipeline(pipeline, variant))
                    .withTexture("Sampler0", atlas).useLightmap().useOverlay().createRenderSetup());
        }
        return types[variant];
    }
}
