package io.github.hiveko.presentationtweaks.fxaa;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.ResourceHandle;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import io.github.hiveko.presentationtweaks.mixin.fxaa.PostPassAccessor;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.resources.Identifier;

/**
 * The world's depth for the bloom pass on Minecraft 1.21.11 to 26.2. These versions clear the main depth after the
 * world, to draw the hand over everything, and the bloom pass runs after that. So right before the clearing the depth
 * is copied ({@code BloomDepthMixin}), once per marked frame. The chain's file names the main depth a second time, as
 * {@code WorldDepth}; {@link Input} stands in for that entry and hands the shader the copy. The shader reads the main
 * depth first, which holds the hand, and the copy where the main depth is empty.
 */
public final class WorldDepth {
    private static final String SAMPLER = "WorldDepth";
    // The render thread owns the texture and its view for the same lifetime.
    private static final WorldDepth CURRENT = new WorldDepth();
    private GpuTexture copy;
    private GpuTextureView view;
    private boolean fresh = false;

    private WorldDepth() {}

    static void beginFrame() { CURRENT.fresh = false; }

    /** Called right before the game clears the depth. A frame whose depth was not kept is not given a glow. */
    public static void keep(GameRenderer renderer) {
        if (BloomPass.marking()) CURRENT.capture(renderer);
    }

    private void capture(GameRenderer renderer) {
        try {
            GpuTexture depth = FxaaGame.mainTarget(renderer).getDepthTexture();
            if (depth == null) return;
            int width = depth.getWidth(0);
            int height = depth.getHeight(0);
            // A failed view allocation can leave the texture behind if the frame skips the bloom pass.
            if (copy == null || view == null || copy.isClosed() || copy.getWidth(0) != width
                    || copy.getHeight(0) != height || copy.getFormat() != depth.getFormat()) {
                closeTextures();
                copy = RenderSystem.getDevice().createTexture("PT Bloom world depth",
                        GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, depth.getFormat(), width, height, 1, 1);
                view = RenderSystem.getDevice().createTextureView(copy);
            }
            RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(depth, copy, 0, 0, 0, 0, 0, width, height);
            fresh = true;
        } catch (RuntimeException failure) {
            BloomPass.depthFailed(failure);
        }
    }

    /** Before a marked frame's pass is added: the entries of the chain read the copy. */
    static void prepare(List<PostPass> passes) {
        if (!CURRENT.fresh) throw new IllegalStateException("The world's depth was not kept");
        for (PostPass pass : passes) {
            List<PostPass.Input> inputs = ((PostPassAccessor) pass).presentationTweaks$inputs();
            for (int i = 0; i < inputs.size(); i++) {
                PostPass.Input input = inputs.get(i);
                if (SAMPLER.equals(input.samplerName()) && !(input instanceof Input)) inputs.set(i, new Input(input));
            }
        }
    }

    static void release() { CURRENT.closeTextures(); }

    private void closeTextures() {
        fresh = false;
        if (view != null) view.close();
        if (copy != null) copy.close();
        view = null;
        copy = null;
    }

    private record Input(PostPass.Input fromFile) implements PostPass.Input {
        @Override
        public void addToPass(com.mojang.blaze3d.framegraph.FramePass pass, Map<Identifier, ResourceHandle<RenderTarget>> targets) {
            fromFile.addToPass(pass, targets);
        }

        @Override
        public void cleanup(Map<Identifier, ResourceHandle<RenderTarget>> targets) {
            fromFile.cleanup(targets);
        }

        @Override
        public GpuTextureView texture(Map<Identifier, ResourceHandle<RenderTarget>> targets) {
            GpuTextureView view = CURRENT.view;
            return view != null && !view.isClosed() ? view : fromFile.texture(targets);
        }

        @Override
        public String samplerName() { return fromFile.samplerName(); }

        @Override
        public boolean bilinear() { return fromFile.bilinear(); }
    }
}
