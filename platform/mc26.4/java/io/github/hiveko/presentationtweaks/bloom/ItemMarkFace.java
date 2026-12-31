package io.github.hiveko.presentationtweaks.bloom;

import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.item.ItemStackRenderState.FoilType;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.util.ARGB;

/**
 * What an item's mark takes over from the item's own draw. In the last step of Improved Transparency the mark's
 * shader takes the face itself out of what lies in front, so it has to know how opaque the game drew it: the
 * texture's alpha times the tint's, and with the enchantment glint at least the glint's.
 */
public final class ItemMarkFace {
    private ItemMarkFace() {}

    /** White with the alpha of the colour the game gives this face. The colour itself could be an instruction to a pack's shader. */
    public static int colour(ItemFeatureRenderer.Submit submit, BakedQuad.MaterialInfo material) {
        if (!material.isTinted()) return -1;
        int[] tints = submit.tintLayers();
        int index = material.tintIndex();
        return index >= 0 && index < tints.length ? ARGB.white(ARGB.alpha(tints[index])) : -1;
    }

    /** The draw type of the mark, from the one of the item's kind of light. */
    public static RenderType type(ItemFeatureRenderer.Submit submit, RenderType mark) {
        FoilType foil = submit.foilType();
        return foil == FoilType.STANDARD || foil == FoilType.SPECIAL ? MarkSetup.glint(mark) : mark;
    }
}
