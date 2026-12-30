package io.github.hiveko.presentationtweaks.fxaa;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;

/** What {@link BloomPass} asks of the game and Minecraft 26.2 answers in its own way. */
final class BloomGame {
    private BloomGame() {}

    static boolean improvedTransparency(Minecraft mc) {
        return mc.options != null && mc.options.improvedTransparency().get();
    }

    /** Whether depth runs from 0 to 1 in the device's clip space (Vulkan, and OpenGL where the driver can). */
    static boolean zeroToOne() {
        return RenderSystem.getDevice().getDeviceInfo().isZZeroToOne();
    }

    /** The projection the world of this frame was drawn with. */
    static Matrix4f projection(GameRenderer renderer) {
        var camera = renderer.gameRenderState().levelRenderState.cameraRenderState;
        return camera == null ? null : camera.projectionMatrix;
    }
}
