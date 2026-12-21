package io.github.hiveko.presentationtweaks.fxaa;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Map;
import java.util.WeakHashMap;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import io.github.hiveko.presentationtweaks.mixin.fxaa.PostChainAccessor;
import io.github.hiveko.presentationtweaks.mixin.fxaa.PostPassAccessor;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import org.lwjgl.system.MemoryStack;

/**
 * Sends the three FXAA values of the chosen quality level to the shader (26.4): the block {@code FxaaConfig} of
 * fxaa.json. The game creates that block's buffer from the file's values; this writes the level's values into it,
 * and only again when they change. A buffer the game made read-only is replaced once by a writable one. The
 * vignette's colour goes into its own block the same way.
 * <p>
 * Moved here from Hiveko's OpenGL build of Salt's Anti Aliasing (branch mc26.4), where this class was written.
 */
final class FxaaUniforms {
    private static final String FXAA_UNIFORM = "FxaaConfig";
    private static final int WRITABLE_UNIFORM_USAGE = GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST;
    private static final Map<GpuBuffer, Integer> LAST_UPLOADED_HASHES = new WeakHashMap<>();

    private FxaaUniforms() {}

    static void update(PostChain chain, float subpixel, float edgeThreshold, float minContrast) {
        for (PostPass pass : ((PostChainAccessor) chain).presentationTweaks$passes()) {
            Map<String, GpuBuffer> uniforms = ((PostPassAccessor) pass).presentationTweaks$customUniforms();
            write(uniforms, FXAA_UNIFORM, subpixel, edgeThreshold, minContrast);
        }
    }

    /**
     * Writes these values to the start of the named block of one pass; a block the pass does not have is skipped.
     * Also used for the vignette's colour (see FxaaVignette).
     */
    static void write(Map<String, GpuBuffer> uniforms, String name, float... values) {
        GpuBuffer previous = uniforms.get(name);
        if (previous == null) return;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            ByteBuffer data = stack.malloc((int) previous.size()).order(ByteOrder.nativeOrder());
            for (float value : values) {
                if (data.remaining() >= Float.BYTES) data.putFloat(value);
            }
            while (data.hasRemaining()) data.put((byte) 0);
            data.flip();
            int hash = hash(data);
            GpuBuffer target = previous;
            if (previous.isClosed() || (previous.usage() & GpuBuffer.USAGE_COPY_DST) == 0) {
                target = RenderSystem.getDevice().createBuffer(() -> "Presentation Tweaks " + name,
                        WRITABLE_UNIFORM_USAGE, data);
                GpuBuffer old = uniforms.put(name, target);
                if (old != null && !old.isClosed()) old.close();
                LAST_UPLOADED_HASHES.remove(old);
                LAST_UPLOADED_HASHES.put(target, hash);
                return;
            }
            Integer last = LAST_UPLOADED_HASHES.get(target);
            if (last != null && last == hash) return;
            RenderSystem.getDevice().createCommandEncoder().writeToBuffer(target.slice(), data);
            LAST_UPLOADED_HASHES.put(target, hash);
        }
    }

    private static int hash(ByteBuffer data) {
        ByteBuffer copy = data.duplicate();
        int hash = 1;
        while (copy.hasRemaining()) hash = 31 * hash + copy.get();
        return hash;
    }
}
