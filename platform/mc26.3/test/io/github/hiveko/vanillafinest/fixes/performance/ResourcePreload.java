package io.github.hiveko.vanillafinest.fixes.performance;

import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.GpuTextureView;

/** Test the reflected 26.3 warm-up signature with no device. */
public final class ResourcePreload {
    private ResourcePreload() {}

    public static boolean warmPost16(RenderPipeline pipeline, GpuTextureView view) {
        return pipeline != null && view.texture().getFormat() == GpuFormat.RGBA16_FLOAT;
    }
}
