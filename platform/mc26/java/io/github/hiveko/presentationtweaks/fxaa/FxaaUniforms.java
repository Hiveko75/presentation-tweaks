package io.github.hiveko.presentationtweaks.fxaa;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Map;
import java.util.WeakHashMap;

import com.mojang.blaze3d.systems.RenderSystem;
import io.github.hiveko.presentationtweaks.halo.SkyHalo;
import io.github.hiveko.presentationtweaks.mixin.fxaa.PostChainAccessor;
import io.github.hiveko.presentationtweaks.mixin.fxaa.PostPassAccessor;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import org.lwjgl.system.MemoryStack;

/**
 * Sends the three FXAA values of the chosen quality level to the shader: the block {@code FxaaConfig} of
 * fxaa.json. The game creates that block's buffer from the file's values; this writes the level's values into it,
 * and only again when they change. A buffer the game made read-only is replaced once by a writable one. The
 * vignette's colour goes into its own block the same way.
 * <p>
 * Moved here from Hiveko's OpenGL build of Salt's Anti Aliasing (branch mc26.4), where this class was written.
 */
final class FxaaUniforms {
    private static final String FXAA_UNIFORM = "FxaaConfig";
    private static final String HALO_UNIFORM = "SkyHalo";
    private static final float[] NO_HALO = new float[SkyHalo.FLOATS];
    private static final int WRITABLE_UNIFORM_USAGE = UniformUsage.UNIFORM | UniformUsage.COPY_DST;
    private static final Map<Object, Integer> LAST_UPLOADED_HASHES = new WeakHashMap<>();

    private FxaaUniforms() {}

    static void update(PostChain chain, float subpixel, float edgeThreshold, float minContrast) {
        for (PostPass pass : ((PostChainAccessor) chain).presentationTweaks$passes()) {
            write((PostPassAccessor) pass, FXAA_UNIFORM, subpixel, edgeThreshold, minContrast);
        }
    }

    /** The sun and moon halo of this frame; null puts the block back to none. */
    static void halo(PostChain chain, float[] values) {
        for (PostPass pass : ((PostChainAccessor) chain).presentationTweaks$passes()) {
            write((PostPassAccessor) pass, HALO_UNIFORM, values == null ? NO_HALO : values);
        }
    }

    /**
     * Writes these values to the start of the named block of one pass; a block the pass does not have is skipped.
     * Also used for the vignette's colour (see FxaaVignette).
     */
    static void write(PostPassAccessor pass, String name, float... values) {
        var uniforms = pass.presentationTweaks$customUniforms();
        var previous = uniforms.get(name);
        if (previous == null) return;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            ByteBuffer data = stack.malloc((int) previous.size()).order(ByteOrder.nativeOrder());
            for (float value : values) {
                if (data.remaining() >= Float.BYTES) data.putFloat(value);
            }
            while (data.hasRemaining()) data.put((byte) 0);
            data.flip();
            int hash = hash(data);
            var target = previous;
            if (previous.isClosed() || (previous.usage() & UniformUsage.COPY_DST) == 0) {
                target = RenderSystem.getDevice().createBuffer(() -> "Presentation Tweaks " + name,
                        WRITABLE_UNIFORM_USAGE, data);
                var old = uniforms.put(name, target);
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
