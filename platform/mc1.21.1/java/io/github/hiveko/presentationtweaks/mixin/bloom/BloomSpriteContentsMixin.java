package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.hiveko.presentationtweaks.bloom.BloomSettings;
import io.github.hiveko.presentationtweaks.bloom.BloomSprites;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.SpriteContentsExtension;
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
 * nothing reads the pixels later from another thread. Only textures that Sodium found translucent (it looks when the
 * picture is stored, earlier in the constructor) are looked at; for those one copy of the pixels is made and
 * dropped again.
 */
@Mixin(SpriteContents.class)
public abstract class BloomSpriteContentsMixin implements BloomSprites.Info {
    @Shadow @Final private NativeImage originalImage;
    @Unique private boolean presentationTweaks$scanned;
    @Unique private boolean presentationTweaks$nearlyOpaque;

    /** Every constructor ends here; a short one calls the long one, so the second visit finds the work done. */
    @Inject(method = "<init>*", at = @At("TAIL"))
    private void presentationTweaks$classify(CallbackInfo ci) {
        // without the supported set-up Sodium may not be there
        if (presentationTweaks$scanned || !BloomSettings.available()) return;
        presentationTweaks$scanned = true;
        try {
            if ((Object) this instanceof SpriteContentsExtension sodium && sodium.sodium$hasTranslucentPixels() && originalImage != null)
                presentationTweaks$nearlyOpaque = BloomSprites.nearlyOpaque(originalImage.getPixelsRGBA());
        } catch (RuntimeException unreadable) {
            presentationTweaks$nearlyOpaque = false;
        }
    }

    @Override
    public boolean presentationTweaks$nearlyOpaque() {
        return presentationTweaks$nearlyOpaque;
    }
}
