package io.github.hiveko.presentationtweaks.fxaa;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix3x2fc;

/** Only a single, untransformed vignette drawn before the rest of the HUD can move into FXAA. */
final class VignetteFinder<T> {
    private boolean visited;
    private T first;

    void visit(T vignette) {
        if (!visited) first = vignette;
        else if (vignette != null) first = null;
        visited = true;
    }

    T firstOnly() {
        return first;
    }

    static HudVignette fullScreenVignette(GameRenderer renderer) {
        var blit = FxaaGame.firstVignette(renderer);
        if (blit == null) return null;
        var texture = blit.textureSetup().texure0();
        if (texture == null || texture.isClosed() || blit.scissorArea() != null) return null;
        var window = Minecraft.getInstance().getWindow();
        if (!coversWindow(blit.x0(), blit.y0(), blit.x1(), blit.y1(),
                window.getGuiScaledWidth(), window.getGuiScaledHeight())) return null;
        if (!fullTexture(blit.u0(), blit.v0(), blit.u1(), blit.v1()) || !identity(blit.pose())) return null;
        return new HudVignette(blit, texture, FxaaGame.linear(blit), blit.color());
    }

    static boolean coversWindow(float x, float y, float right, float bottom, int width, int height) {
        return x == 0 && y == 0 && right == width && bottom == height;
    }

    static boolean fullTexture(float u, float v, float endU, float endV) {
        return u == 0 && v == 0 && endU == 1 && endV == 1;
    }

    static boolean identity(Matrix3x2fc pose) {
        return pose.m00() == 1 && pose.m01() == 0 && pose.m10() == 0 && pose.m11() == 1
                && pose.m20() == 0 && pose.m21() == 0;
    }
}
