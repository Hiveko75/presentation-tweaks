package io.github.hiveko.presentationtweaks.fxaa;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import io.github.hiveko.presentationtweaks.mixin.fxaa.RenderTargetAccessor;

/**
 * The 8-bit picture FXAA writes (26.4). After FXAA it stands in for the main picture: the main render target and
 * this one trade their colour textures, so the HUD, the menu blur, screenshots and the copy to the window all use
 * the 8-bit result directly and nothing is copied back. The main target keeps its own depth texture and stays the
 * same object, so code that holds on to the target itself is not affected.
 * <p>
 * The trade is undone before the next world frame is drawn, and before the main target's textures are destroyed
 * (window resize, a mod that changes the main picture's format, shutdown), so the main target always destroys and
 * recreates its own texture.
 * <p>
 * Moved here from Hiveko's OpenGL build of Salt's Anti Aliasing (branch mc26.4), where this class was written.
 */
final class ResolvedScene {
    private static final String LABEL = "Presentation Tweaks / FXAA result";

    private TextureTarget target;
    /** The main target while it shows the 8-bit result; null while it holds its own colour texture. */
    private RenderTarget shownOn;

    /** The target FXAA draws into, sized like the main target. The main target holds its own texture afterwards. */
    RenderTarget prepare(RenderTarget main) {
        restore();
        if (target == null) {
            target = new TextureTarget(LABEL, main.width, main.height, GpuFormat.RGBA8_UNORM, null);
        } else if (target.width != main.width || target.height != main.height || target.getColorTexture() == null) {
            target.resize(main.width, main.height);
        }
        return target;
    }

    /** Makes the FXAA result the main picture until {@link #restore()}. */
    void showOn(RenderTarget main) {
        if (target == null || shownOn != null || main.getColorTexture() == null || target.getColorTexture() == null) {
            return;
        }
        trade(main, target);
        shownOn = main;
    }

    /** Gives the main target its own colour texture back. */
    void restore() {
        RenderTarget main = shownOn;
        if (main != null) {
            shownOn = null;
            trade(main, target);
        }
    }

    /** Called before any render target destroys its textures. */
    void beforeDestroy(RenderTarget destroyed) {
        if (destroyed == shownOn) restore();
    }

    void close() {
        restore();
        if (target != null) {
            target.destroyBuffers();
            target = null;
        }
    }

    private static void trade(RenderTarget first, RenderTarget second) {
        RenderTargetAccessor a = (RenderTargetAccessor) first;
        RenderTargetAccessor b = (RenderTargetAccessor) second;
        GpuTexture texture = first.getColorTexture();
        GpuTextureView view = first.getColorTextureView();
        a.presentationTweaks$setColorTexture(second.getColorTexture());
        a.presentationTweaks$setColorTextureView(second.getColorTextureView());
        b.presentationTweaks$setColorTexture(texture);
        b.presentationTweaks$setColorTextureView(view);
    }
}
