package io.github.hiveko.presentationtweaks.mixin.fxaa;

import java.util.List;
import java.util.Map;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * FXAA: the value blocks of a post pass, to write the FXAA values (see FxaaUniforms), and its texture
 * entries, to hand it the vignette texture (see FxaaVignette).
 */
@Mixin(PostPass.class)
public interface PostPassAccessor {
    @Accessor("customUniforms")
    Map<String, GpuBuffer> presentationTweaks$customUniforms();

    @Accessor("inputs")
    List<PostPass.Input> presentationTweaks$inputs();
    @Accessor("outputTargetId")
    Identifier presentationTweaks$outputTargetId();
}
