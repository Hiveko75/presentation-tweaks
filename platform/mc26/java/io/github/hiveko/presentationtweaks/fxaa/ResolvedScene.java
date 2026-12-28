package io.github.hiveko.presentationtweaks.fxaa;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import io.github.hiveko.presentationtweaks.mixin.fxaa.RenderTargetAccessor;

/**
 * The 8-bit picture FXAA writes. After FXAA it stands in for the main picture: the main render target and
 * this one trade their colour textures, so the HUD, the menu blur, screenshots and the copy to the window all use
 * the 8-bit result directly and nothing is copied back. The main target keeps its own depth texture and stays the
 * same object, so code that holds on to the target itself is not affected.
 * <p>
 * The trade is undone before the next world frame is drawn, and before the main target's textures are destroyed
 * (window resize, a mod that changes the main picture's format, shutdown), so the main target always destroys and
 * recreates its own texture. This picture is dropped along with them: while it stood in, it was drawn on together
 * with the main target's depth texture, and Minecraft 26.1.2 and older keep that pairing on the colour texture by
 * the depth texture's number, which a new depth texture can get again.
 * <p>
 * Moved here from Hiveko's OpenGL build of Salt's Anti Aliasing (branch mc26.4), where this class was written.
 */
final class ResolvedScene {
    private static final String LABEL = "Presentation Tweaks / FXAA result";

    private TextureTarget target;
    /** The main target while it shows the 8-bit result; null while it holds its own colour texture. */
    private RenderTarget shownOn;
    /** The main target this picture was last prepared for. */
    private RenderTarget preparedFor;

    /** The target FXAA draws into, sized like the main target. The main target holds its own texture afterwards. */
    RenderTarget prepare(RenderTarget main) {
        restore();
        if (target == null) {
            target = FxaaGame.newResultTarget(LABEL, main.width, main.height);
        } else if (target.width != main.width || target.height != main.height || target.getColorTexture() == null) {
            target.resize(main.width, main.height);
        }
        preparedFor = main;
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

    /** Whether the FXAA result is the main picture now. */
    /** The original colour texture can be parked here between frames. Read it without swapping it back. */
    RenderTarget colorOwner(RenderTarget main) {
        return main != null && shownOn == main ? target : main;
    }

    boolean shown() {
        return shownOn != null;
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
        if (destroyed == preparedFor) close();
    }

    void close() {
        restore();
        preparedFor = null;
        if (target != null) {
            TextureTarget old = target;
            target = null;
            old.destroyBuffers();
        }
    }

    private static void trade(RenderTarget first, RenderTarget second) {
        RenderTargetAccessor a = (RenderTargetAccessor) first;
        RenderTargetAccessor b = (RenderTargetAccessor) second;
        var texture = first.getColorTexture();
        var view = first.getColorTextureView();
        a.presentationTweaks$setColorTexture(second.getColorTexture());
        a.presentationTweaks$setColorTextureView(second.getColorTextureView());
        b.presentationTweaks$setColorTexture(texture);
        b.presentationTweaks$setColorTextureView(view);
    }
}
