package io.github.hiveko.presentationtweaks.fxaa;

import java.util.Map;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.ResourceHandle;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.resources.Identifier;

final class VignetteInput extends VignetteSource {
    VignetteInput(PostPass.Input fromFile) {
        super(fromFile);
    }

    @Override
    public GpuTextureView texture(Map<Identifier, ResourceHandle<RenderTarget>> targets) {
        var texture = vignette == null ? null : vignette.texture();
        return texture != null && !texture.isClosed() ? texture : fromFile.texture(targets);
    }
}
