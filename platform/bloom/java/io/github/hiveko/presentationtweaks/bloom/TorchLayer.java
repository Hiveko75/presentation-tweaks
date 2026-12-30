package io.github.hiveko.presentationtweaks.bloom;

import net.caffeinemc.mods.sodium.client.render.chunk.terrain.material.DefaultMaterials;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.material.Material;
import net.caffeinemc.mods.sodium.client.render.texture.SpriteFinderCache;
import net.caffeinemc.mods.sodium.client.render.model.MutableQuadViewImpl;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

/** The block and face APIs shared by Sodium on 1.21.11 and 26.x. */
public final class TorchLayer {
    private TorchLayer() {}

    /**
     * A torch face that is translucent only by a hair goes into the cut-out layer. The game puts a face into the
     * translucent layer when any texel of it has an alpha between 1 and 254, and a pack can use an alpha just under
     * 255 as a signal for its own shaders (Weskerson's Torches gives the burning head 252). The translucent layer is
     * blended, so the bloom mark cannot be written there. In the cut-out layer the face looks nearly the same (texels this
     * close to opaque lose at most 3% of what was behind them) and can glow. Hiveko, 28 December: keep this.
     * Kept narrow, because the change is in the mesh and so also in frames that draw without bloom: only lit torches,
     * only while meshes are tagged at all, only textures that are nearly opaque in every texel (answered when the
     * texture was loaded, see BloomSprites), and only faces whose own vertex colours are fully opaque. A torch face
     * with really soft texels or a see-through tint keeps its layer.
     */
    public static Material select(int flags, Material material, MutableQuadViewImpl quad) {
        if ((flags & BlockGlow.TORCH) != 0 && material.isTranslucent() && opaqueVertices(quad)) {
            TextureAtlasSprite sprite = quad.sprite(SpriteFinderCache.forBlockAtlas());
            if (sprite != null && BloomSprites.nearlyOpaque(sprite.contents()))
                return DefaultMaterials.forChunkLayer(ChunkSectionLayer.CUTOUT);
        }
        return material;
    }

    static boolean opaqueVertices(MutableQuadViewImpl quad) {
        for (int vertex = 0; vertex < 4; vertex++) {
            if ((quad.baseColor(vertex) >>> 24) != 0xFF) return false;
        }
        return true;
    }
}
