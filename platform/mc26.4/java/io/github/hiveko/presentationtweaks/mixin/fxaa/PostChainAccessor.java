package io.github.hiveko.presentationtweaks.mixin.fxaa;

import java.util.List;

import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** FXAA (26.4): the passes of a post chain, to reach the FXAA pass's values (see FxaaUniforms). */
@Mixin(PostChain.class)
public interface PostChainAccessor {
    @Accessor("passes")
    List<PostPass> presentationTweaks$passes();
}
