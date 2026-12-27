package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.hiveko.presentationtweaks.mixin.bloom.BloomSpriteImageAccessor;
import net.minecraft.client.renderer.texture.SpriteContents;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Tells textures that are see-through only by a hair from those that really are.
 *
 * <p>The game draws a block face in the translucent layer as soon as one texel of it has an alpha that is neither 0
 * nor 255. Some resource packs give a torch's burning head an alpha just under 255 as a signal for their own item
 * shaders (Weskerson's Torches: 252). Such a face looks opaque, yet it lands in the blended layer, where the bloom mark
 * cannot be written. A texture counts as nearly opaque when every texel is either fully clear or at least
 * {@link #NEARLY_OPAQUE} of 255; a flame with soft edges does not, and keeps its layer.</p>
 *
 * <p>Asked from the chunk meshing threads, once per texture; the answers are kept until the texture is gone.</p>
 */
public final class BloomSprites {
    private static final int NEARLY_OPAQUE = 240;
    private static final Map<SpriteContents, Boolean> ANSWERS = Collections.synchronizedMap(new WeakHashMap<>());

    private BloomSprites() {}

    public static boolean nearlyOpaque(SpriteContents contents) {
        if (contents == null) return false;
        Boolean known = ANSWERS.get(contents);
        if (known != null) return known;
        boolean answer = scan(contents);
        ANSWERS.put(contents, answer);
        return answer;
    }

    private static boolean scan(SpriteContents contents) {
        try {
            NativeImage image = ((BloomSpriteImageAccessor) (Object) contents).pt$originalImage();
            if (image == null) return false;
            int width = image.getWidth(), height = image.getHeight();
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    int alpha = image.getPixel(x, y) >>> 24;
                    if (alpha != 0 && alpha < NEARLY_OPAQUE) return false;
                }
            }
            return true;
        } catch (RuntimeException closedOrUnreadable) {
            // the texture is being replaced (resource reload); the face keeps its layer
            return false;
        }
    }
}
