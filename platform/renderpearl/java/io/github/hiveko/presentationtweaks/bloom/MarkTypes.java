package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import io.github.hiveko.presentationtweaks.bloom.MarkShaders.Rules;
import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.Identifier;

/** Mark types are used only on the render thread. Pipeline identities survive resource reloads. */
final class MarkTypes {
    private static final Identifier ENTITY = Identifier.withDefaultNamespace("core/entity");
    private static final Identifier ITEM = Identifier.withDefaultNamespace("core/item");
    private static final Map<Rules, BloomCreaturePipeline> PIPELINES = new HashMap<>();
    private static final Map<Rules, Map<Identifier, RenderType>> TYPES = new HashMap<>();
    private static final int ATLAS_SIZE = BloomItemGlow.VARIANTS;
    private static final int FORMAT_SIZE = BloomItemPipeline.ATLASES * ATLAS_SIZE;
    private static final RenderType[] ITEMS = new RenderType[2 * FORMAT_SIZE];
    private static final RenderType[] FRAMES = new RenderType[4];

    private MarkTypes() {}

    /** The rules for a mark that follows {@code source}, the glowing layer's own draw type, or null for a pack's texture. Null if they cannot be read. */
    private static Rules rules(boolean dark, RenderType source, GpuFormat format) {
        if (source == null) return new Rules(dark, false, MarkShaders.PACK_CUTOUT, format);
        var from = MarkSetup.pipeline(source);
        if (from == null) return null;
        String cutout = MarkShaders.cutout(from.getShaderDefines().values().get("ALPHA_CUTOUT"));
        if (cutout == null) return null;
        return new Rules(dark, from.isCull(), cutout, format);
    }

    static void resetCreatures() {
        TYPES.clear();
    }

    static RenderType creature(Identifier texture, boolean dark, RenderType source, GpuFormat format) {
        Rules rules = rules(dark, source, format);
        if (rules == null) return null;
        Map<Identifier, RenderType> types = TYPES.computeIfAbsent(rules, made -> new HashMap<>());
        RenderType type = types.get(texture);
        if (type != null) return type;
        BloomCreaturePipeline pipeline = PIPELINES.get(rules);
        if (pipeline == null) {
            var base = MarkSetup.pipeline(RenderTypes.entityCutout(texture));
            if (base == null || base.getColorTargetStates().size() != 1 || base.getDepthStencilState() == null
                    || !ENTITY.equals(base.getShaders().get(ShaderType.VERTEX))
                    || base.getShaderDefines().flags().contains("EMISSIVE")) return null;
            pipeline = new BloomCreaturePipeline(base, rules);
            PIPELINES.put(rules, pipeline);
        }
        type = MarkSetup.create("pt_bloom_creature_mark", pipeline, texture);
        types.put(texture, type);
        return type;
    }

    static int slot(int atlas, int variant, GpuFormat format) {
        if (atlas < 0 || atlas >= BloomItemPipeline.ATLASES || variant < 0 || variant >= ATLAS_SIZE) return -1;
        return variant + atlas * ATLAS_SIZE + (format == GpuFormat.RGBA32_FLOAT ? FORMAT_SIZE : 0);
    }

    static RenderType frame(boolean dark) {
        GpuFormat format = BloomPass.format();
        if (format != GpuFormat.RGBA16_FLOAT && format != GpuFormat.RGBA32_FLOAT) return null;
        int slot = (dark ? 1 : 0) + (format == GpuFormat.RGBA32_FLOAT ? 2 : 0);
        if (FRAMES[slot] == null) {
            // Match BlockModelRenderState.submitWithZOffset, including More Culling's visible frame draw.
            var base = MarkSetup.pipeline(RenderTypes.entitySolidZOffsetForward(TextureAtlas.LOCATION_BLOCKS));
            if (base == null || base.getColorTargetStates().size() != 1 || base.getDepthStencilState() == null
                    || !ENTITY.equals(base.getShaders().get(ShaderType.VERTEX))
                    || base.getShaderDefines().flags().contains("EMISSIVE")) return null;
            int variant = dark ? MarkShaders.FRAME_DARK : MarkShaders.FRAME;
            var pipeline = BloomItemPipeline.create(base, variant, format);
            FRAMES[slot] = MarkSetup.frame(pipeline, TextureAtlas.LOCATION_BLOCKS);
        }
        return FRAMES[slot];
    }

    static RenderType item(int atlas, int variant, GpuFormat format) {
        int slot = slot(atlas, variant, format);
        if (slot < 0) return null;
        if (ITEMS[slot] == null) {
            RenderType sheet = atlas == 0 ? Sheets.cutoutBlockItemSheet() : Sheets.cutoutItemSheet();
            var base = MarkSetup.pipeline(sheet);
            if (base == null || base.getColorTargetStates().size() != 1 || base.getDepthStencilState() == null
                    || !ITEM.equals(base.getShaders().get(ShaderType.VERTEX))) return null;
            ITEMS[slot] = MarkSetup.create("pt_bloom_item_mark_" + slot, BloomItemPipeline.create(base, variant, format),
                    atlas == 0 ? TextureAtlas.LOCATION_BLOCKS : TextureAtlas.LOCATION_ITEMS);
        }
        return ITEMS[slot];
    }
}
