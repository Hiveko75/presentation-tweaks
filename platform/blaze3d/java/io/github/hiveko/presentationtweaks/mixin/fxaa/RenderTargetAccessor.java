package io.github.hiveko.presentationtweaks.mixin.fxaa;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** FXAA: lets the FXAA result and the main target trade their colour textures (see ResolvedScene). */
@Mixin(RenderTarget.class)
public interface RenderTargetAccessor {
    @Accessor("colorTexture")
    void presentationTweaks$setColorTexture(GpuTexture texture);

    @Accessor("colorTextureView")
    void presentationTweaks$setColorTextureView(GpuTextureView view);
}
