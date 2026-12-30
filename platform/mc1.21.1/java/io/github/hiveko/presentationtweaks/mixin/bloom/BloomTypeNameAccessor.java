package io.github.hiveko.presentationtweaks.mixin.bloom;

import net.minecraft.client.renderer.RenderStateShard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Bloom: the name of a draw type, and of each part of its set-up. */
@Mixin(RenderStateShard.class)
public interface BloomTypeNameAccessor {
    @Accessor("name")
    String presentationTweaks$name();
}
