package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.renderer.PostPass;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Pipeline identity is part of the cache key. Use the actual post pass from the shader manager. */
@Mixin(PostPass.class)
public interface BloomPostPassAccessor {
    @Accessor("pipeline")
    RenderPipeline presentationTweaks$bloomPipeline();
}
