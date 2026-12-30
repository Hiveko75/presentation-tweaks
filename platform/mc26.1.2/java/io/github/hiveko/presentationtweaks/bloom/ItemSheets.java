package io.github.hiveko.presentationtweaks.bloom;

import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

/** The draw types this version gives item faces, by the texture atlas they read. */
final class ItemSheets {
    /** The vertex stage of all of them. */
    static final Identifier VERTEX = Identifier.withDefaultNamespace("core/item");

    private ItemSheets() {}

    /** 0: the block atlas, 1: the item atlas, -1: neither. */
    static int atlas(RenderType type) {
        if (type == Sheets.cutoutBlockItemSheet() || type == Sheets.translucentBlockItemSheet()) return 0;
        if (type == Sheets.cutoutItemSheet() || type == Sheets.translucentItemSheet()) return 1;
        return -1;
    }

    /** The draw type the mark's pipeline is made from. */
    static RenderType base(int atlas) {
        return atlas == 0 ? Sheets.cutoutBlockItemSheet() : Sheets.cutoutItemSheet();
    }
}
