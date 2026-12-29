package io.github.hiveko.presentationtweaks.mixin.bloom;

import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Bloom: which texture one entry of a draw type's set-up names. */
@Mixin(targets = "net.minecraft.client.renderer.rendertype.RenderSetup$TextureBinding")
public interface BloomTextureBindingAccessor {
    @Accessor("location")
    Identifier presentationTweaks$location();
}
