package io.github.hiveko.presentationtweaks.skyfade;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.framegraph.FrameGraphBuilder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import io.github.hiveko.presentationtweaks.skyfade.config.SkyFadeConfig;
import java.util.function.Supplier;
import net.minecraft.client.renderer.LevelTargetBundle;

public final class CloudPass {
    /** Read the cloud callback at execution, after the game adds its clouds pass. */
    public static void add(FrameGraphBuilder frame, LevelTargetBundle targets,
                           GpuBufferSlice fog, Supplier<Runnable> clouds) {
        newFrame();
        if (!SkyFade.active()) return;
        var pass = frame.addPass("sky_fade_copy_sky");
        targets.main = pass.readsAndWrites(targets.main);
        var main = targets.main;
        pass.executes(() -> {
            RenderTarget target = main.get();
            CloudTexture.copySky(target);
            draw(target, fog, clouds.get());
        });
    }

    /** True from the moment this frame's clouds were drawn until the next frame starts its terrain. */
    private static boolean drawn = false;
    private static boolean failed = false;

    private CloudPass() {}

    static boolean drawn() {
        return drawn;
    }

    /** Called once per frame before the terrain is drawn: the picture of the frame before no longer counts. */
    public static void newFrame() {
        drawn = false;
    }

    /** True when the smooth way is switched on, the fade is drawing and the game drew its clouds a moment ago. */
    private static boolean wanted() {
        return !failed && SkyFadeConfig.cloudsSmoothActive() && SkyFade.skyReady()
                && CloudTarget.INSTANCE.recent();
    }

    /**
     * Draws this frame's clouds into the picture. To be called between the sky and the terrain, while no render pass
     * is open.
     *
     * @param fog    the fog the game draws the terrain and the clouds with
     * @param clouds the game's own call that draws this frame's clouds, or null when it draws none
     */
    public static void draw(RenderTarget main, GpuBufferSlice fog, Runnable clouds) {
        if (main == null || clouds == null || !wanted()) return;
        try {
            var target = CloudTexture.prepare(main);
            if (target == null) return;
            GpuBufferSlice fogBefore = RenderSystem.getShaderFog();
            RenderSystem.setShaderFog(fog);
            try {
                CloudTarget.INSTANCE.draw(target, clouds);
            } finally {
                RenderSystem.setShaderFog(fogBefore);
            }
            drawn = true;
        } catch (RuntimeException e) {
            fail(e);
        }
    }

    /** Switches the cloud picture off for this session after an error (logged once); the shader then uses the pattern. */
    private static void fail(RuntimeException e) {
        drawn = false;
        if (!failed) {
            failed = true;
            SkyFade.LOGGER.error("Could not draw the clouds for Sky Fade's smooth cloud fade; the pattern is used instead", e);
        }
    }
}
