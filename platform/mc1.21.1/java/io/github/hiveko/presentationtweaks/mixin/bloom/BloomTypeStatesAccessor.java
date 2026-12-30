package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.google.common.collect.ImmutableList;
import net.minecraft.client.renderer.RenderStateShard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Bloom: the parts of a draw type's set-up. */
@Mixin(targets = "net.minecraft.client.renderer.RenderType$CompositeState")
public interface BloomTypeStatesAccessor {
    @Accessor("states")
    ImmutableList<RenderStateShard> presentationTweaks$states();
}
