package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.Transparency;
import io.github.hiveko.presentationtweaks.bloom.BloomSprites;
import net.minecraft.client.renderer.texture.SpriteContents;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Works out, while a texture is loaded, whether it is see-through only by a hair (see {@link BloomSprites}), and
 * keeps the answer with the texture. Done at the end of the constructor, on the thread that loads the texture, so
 * nothing reads the pixels later from another thread. Only textures the game itself found translucent are looked at;
 * for those one copy of the pixels is made and dropped again.
 */
@Mixin(SpriteContents.class)
public abstract class BloomSpriteContentsMixin implements BloomSprites.Info {
    @Shadow @Final private NativeImage originalImage;
    @Shadow @Final private Transparency transparency;
    @Unique private boolean presentationTweaks$scanned;
    @Unique private boolean presentationTweaks$nearlyOpaque;

    /** Both constructors end here; the short one calls the long one, so the second visit finds the work done. */
    @Inject(method = "<init>*", at = @At("TAIL"))
    private void presentationTweaks$classify(CallbackInfo ci) {
        if (presentationTweaks$scanned) return;
        presentationTweaks$scanned = true;
        try {
            if (transparency != null && transparency.hasTranslucent() && originalImage != null)
                presentationTweaks$nearlyOpaque = BloomSprites.nearlyOpaque(originalImage.getPixelsABGR());
        } catch (RuntimeException unreadable) {
            presentationTweaks$nearlyOpaque = false;
        }
    }

    @Override
    public boolean presentationTweaks$nearlyOpaque() {
        return presentationTweaks$nearlyOpaque;
    }
}
