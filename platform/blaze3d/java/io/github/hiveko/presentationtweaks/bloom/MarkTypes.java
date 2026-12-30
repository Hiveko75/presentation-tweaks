package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import io.github.hiveko.presentationtweaks.bloom.MarkShaders.Rules;
import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.Identifier;

/** Mark types are used only on the render thread. Pipeline identities survive resource reloads. */
final class MarkTypes {
    private static final Identifier ENTITY = Identifier.withDefaultNamespace("core/entity");
    private static final Map<Rules, BloomCreaturePipeline> PIPELINES = new HashMap<>();
    private static final Map<Rules, Map<Identifier, RenderType>> TYPES = new HashMap<>();
    /** One entry per atlas, rule and picture format that comes up. */
    private record ItemKey(int atlas, int variant, WorldFormat format) {}
    private static final Map<ItemKey, RenderType> ITEMS = new HashMap<>();

    private MarkTypes() {}

    /**
     * The rules for a mark that follows {@code source}, the glowing layer's own draw type, or null for a pack's
     * texture. Null if they cannot be read.
     */
    private static Rules rules(boolean dark, RenderType source, WorldFormat format) {
        if (source == null) return new Rules(dark, false, MarkShaders.PACK_CUTOUT, format);
        return pipelineRules(dark, source.pipeline(), format);
    }

    private static Rules pipelineRules(boolean dark, RenderPipeline from, WorldFormat format) {
        if (from == null) return null;
        String cutout = MarkShaders.cutout(from.getShaderDefines().values().get("ALPHA_CUTOUT"));
        return cutout == null ? null : new Rules(dark, from.isCull(), cutout, format);
    }

    static void resetCreatures() {
        TYPES.clear();
    }

    /** Whether a mark draw can be made from this pipeline, with the game's creature shader as its vertex stage. */
    private static boolean entity(RenderPipeline base) {
        return base != null && PipelineCopy.markable(base) && ENTITY.equals(base.getVertexShader())
                && !base.getShaderDefines().flags().contains("EMISSIVE");
    }

    static RenderType creature(Identifier texture, boolean dark, RenderType source, WorldFormat format) {
        Rules rules = rules(dark, source, format);
        if (rules == null) return null;
        Map<Identifier, RenderType> types = TYPES.computeIfAbsent(rules, made -> new HashMap<>());
        RenderType type = types.get(texture);
        if (type != null) return type;
        BloomCreaturePipeline pipeline = PIPELINES.get(rules);
        if (pipeline == null) {
            RenderPipeline base = RenderTypes.entityCutout(texture).pipeline();
            if (!entity(base)) return null;
            pipeline = new BloomCreaturePipeline(base, rules);
            PIPELINES.put(rules, pipeline);
        }
        type = MarkSetup.create("pt_bloom_creature_mark", pipeline, texture);
        types.put(texture, type);
        return type;
    }

    static RenderType frame(boolean dark) {
        WorldFormat format = BloomPass.format();
        if (format == null) return null;
        int variant = dark ? MarkShaders.FRAME_DARK : MarkShaders.FRAME;
        ItemKey key = new ItemKey(0, variant, format);
        RenderType type = ITEMS.get(key);
        if (type != null) return type;
        // The draw type of the visible frame (BlockModelRenderState.submitWithZOffset), also with More Culling.
        RenderPipeline base = RenderTypes.entitySolidZOffsetForward(TextureAtlas.LOCATION_BLOCKS).pipeline();
        if (!entity(base)) return null;
        type = MarkSetup.frame(new BloomItemPipeline(base, variant, format), TextureAtlas.LOCATION_BLOCKS);
        ITEMS.put(key, type);
        return type;
    }

    static int atlas(RenderType type) {
        return ItemSheets.atlas(type);
    }

    static RenderType item(int atlas, int variant, WorldFormat format) {
        if (atlas < 0 || atlas >= BloomItemPipeline.ATLASES || variant < 0 || variant >= BloomItemGlow.VARIANTS) return null;
        ItemKey key = new ItemKey(atlas, variant, format);
        RenderType type = ITEMS.get(key);
        if (type != null) return type;
        RenderPipeline base = ItemSheets.base(atlas).pipeline();
        if (base == null || !PipelineCopy.markable(base) || !ItemSheets.VERTEX.equals(base.getVertexShader())) return null;
        type = MarkSetup.create("pt_bloom_item_mark_" + atlas + "_" + variant, new BloomItemPipeline(base, variant, format),
                atlas == 0 ? TextureAtlas.LOCATION_BLOCKS : TextureAtlas.LOCATION_ITEMS);
        ITEMS.put(key, type);
        return type;
    }
}
