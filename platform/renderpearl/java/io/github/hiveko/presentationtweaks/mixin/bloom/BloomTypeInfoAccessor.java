package io.github.hiveko.presentationtweaks.mixin.bloom;

import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Bloom: a draw type's name and set-up, to know the glowing layers of creatures and their texture. */
@Mixin(RenderType.class)
public interface BloomTypeInfoAccessor {
    @Accessor("name")
    String presentationTweaks$name();

    @Accessor("state")
    RenderSetup presentationTweaks$setup();
}
