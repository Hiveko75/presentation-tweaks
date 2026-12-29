package io.github.hiveko.presentationtweaks.fxaa;

import java.util.Map;

import com.mojang.blaze3d.framegraph.FramePass;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.ResourceHandle;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.resources.Identifier;

/**
 * The FXAA pass's second texture, {@code Vignette} in fxaa.json. The file names the main picture there, only
 * so that the game has something to bind; this stands in for that entry and gives the game's vignette texture
 * instead in the frames where {@link FxaaVignette} takes the vignette over. In every other frame it behaves like the
 * entry it replaced, and the shader does not read the texture then.
 */
abstract class VignetteSource implements PostPass.Input {
    final PostPass.Input fromFile;
    HudVignette vignette;

    VignetteSource(PostPass.Input fromFile) {
        this.fromFile = fromFile;
    }

    /** For this frame's pass: the texture the game would have drawn the vignette with, and its filter. */
    void show(HudVignette selected) {
        vignette = selected;
    }

    void clear() {
        vignette = null;
    }

    @Override
    public void addToPass(FramePass pass, Map<Identifier, ResourceHandle<RenderTarget>> targets) {
        fromFile.addToPass(pass, targets);
    }

    @Override
    public void cleanup(Map<Identifier, ResourceHandle<RenderTarget>> targets) {
        fromFile.cleanup(targets);
    }

    @Override
    public String samplerName() {
        return fromFile.samplerName();
    }

    @Override
    public boolean bilinear() {
        return vignette != null ? vignette.linear() : fromFile.bilinear();
    }
}
