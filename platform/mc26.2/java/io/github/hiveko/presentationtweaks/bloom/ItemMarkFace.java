package io.github.hiveko.presentationtweaks.bloom;

import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.resources.model.geometry.BakedQuad;

/** What an item's mark takes over from the item's own draw. Nothing on this version: only 26.4 has a use for it. */
public final class ItemMarkFace {
    private ItemMarkFace() {}

    /** The colour of the mark's face: always white. */
    public static int colour(ItemFeatureRenderer.Submit submit, BakedQuad.MaterialInfo material) { return -1; }

    /** The draw type of the mark, from the one of the item's kind of light. */
    public static RenderType type(ItemFeatureRenderer.Submit submit, RenderType mark) { return mark; }
}
