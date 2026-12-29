package io.github.hiveko.presentationtweaks.mixin.bloom;

import java.util.Map;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Bloom: the textures of a draw type's set-up, by sampler name. The entries' class is not public (see BloomTextureBindingAccessor). */
@Mixin(RenderSetup.class)
public interface BloomSetupAccessor {
    @SuppressWarnings("rawtypes")
    @Accessor("textures")
    Map presentationTweaks$textures();
}
