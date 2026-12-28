package io.github.hiveko.presentationtweaks.bloom;

import net.minecraft.client.renderer.texture.SpriteContents;

/**
 * Tells textures that are see-through only by a hair from those that really are.
 *
 * <p>The game draws a block face in the translucent layer as soon as one texel of it has an alpha that is neither 0
 * nor 255. Some resource packs give a torch's burning head an alpha just under 255 as a signal for their own item
 * shaders (Weskerson's Torches: 252, and 249 in one flame texel). Such a face looks opaque, yet it lands in the
 * blended layer, where the bloom mark cannot be written. A texture counts as nearly opaque when every texel is either
 * fully clear or at least {@link #NEARLY_OPAQUE} of 255; a flame with soft edges does not, and keeps its layer.</p>
 *
 * <p>The answer is worked out once, while the texture is loaded and its pixels are still owned by the loading code
 * ({@code BloomSpriteContentsMixin}), and kept with the texture. The chunk meshing threads only read that answer:
 * they never touch the pixels, which a resource reload can free at any moment.</p>
 */
public final class BloomSprites {
    /** At most 7 of 255 short of opaque: under 3% of what is behind the texel can show through. */
    private static final int NEARLY_OPAQUE = 248;

    /** What {@code BloomSpriteContentsMixin} adds to every {@link SpriteContents}. */
    public interface Info {
        boolean presentationTweaks$nearlyOpaque();
    }

    private BloomSprites() {}

    /** From any thread. False for a texture the mixin did not reach. */
    public static boolean nearlyOpaque(SpriteContents contents) {
        return contents instanceof Info info && info.presentationTweaks$nearlyOpaque();
    }

    /** The rule itself, on a copy of the pixels (alpha in the top byte): no texel between clear and nearly opaque. */
    public static boolean nearlyOpaque(int[] pixels) {
        boolean any = false;
        for (int pixel : pixels) {
            int alpha = pixel >>> 24;
            if (alpha == 0 || alpha == 255) continue;
            if (alpha < NEARLY_OPAQUE) return false;
            any = true;
        }
        return any;
    }
}
