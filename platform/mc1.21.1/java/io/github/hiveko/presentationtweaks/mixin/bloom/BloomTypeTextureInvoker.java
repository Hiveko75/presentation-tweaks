package io.github.hiveko.presentationtweaks.mixin.bloom;

import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Bloom: the texture of a draw type. */
@Mixin(targets = "net.minecraft.client.renderer.RenderStateShard$EmptyTextureStateShard")
public interface BloomTypeTextureInvoker {
    @Invoker("cutoutTexture")
    Optional<ResourceLocation> presentationTweaks$cutoutTexture();
}
