package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.SpriteContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The pixels of a texture as the resource packs gave them, read once per texture by {@code BloomSprites}. */
@Mixin(SpriteContents.class)
public interface BloomSpriteImageAccessor {
    @Accessor("originalImage")
    NativeImage pt$originalImage();
}
