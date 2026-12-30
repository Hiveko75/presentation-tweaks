package io.github.hiveko.presentationtweaks.mixin.bloom;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Bloom: whether an on/off part of a draw type's set-up is on. */
@Mixin(targets = "net.minecraft.client.renderer.RenderStateShard$BooleanStateShard")
public interface BloomTypeSwitchAccessor {
    @Accessor("enabled")
    boolean presentationTweaks$enabled();
}
