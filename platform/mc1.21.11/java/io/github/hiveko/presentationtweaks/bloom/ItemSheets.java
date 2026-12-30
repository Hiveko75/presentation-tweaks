package io.github.hiveko.presentationtweaks.bloom;

import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.Identifier;

/**
 * The draw types this version gives item faces, by the texture atlas they read. There are two vertex shaders for them,
 * which place a face with the same line of code: the mob one for solid and cut-out block items, and one for
 * everything see-through. The mark uses the first for all, as the game itself draws the enchantment glint over both
 * with a third one.
 */
final class ItemSheets {
    /** The vertex stage of the item marks. */
    static final Identifier VERTEX = Identifier.withDefaultNamespace("core/entity");

    private ItemSheets() {}

    /** 0: the block atlas, 1: the item atlas, -1: neither. */
    static int atlas(RenderType type) {
        if (type == Sheets.cutoutBlockSheet() || type == Sheets.translucentBlockItemSheet() || type == Sheets.solidBlockSheet()) return 0;
        return type == Sheets.translucentItemSheet() ? 1 : -1;
    }

    /** The draw type the mark's pipeline is made from. */
    static RenderType base(int atlas) {
        return RenderTypes.entityCutout(atlas == 0 ? TextureAtlas.LOCATION_BLOCKS : TextureAtlas.LOCATION_ITEMS);
    }
}
