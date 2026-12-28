package io.github.hiveko.presentationtweaks.fxaa;
import com.mojang.blaze3d.framegraph.FrameGraphBuilder;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.PostChain;
final class BloomPass {
    void retry() {}
    void reloaded() {}
    PostChain cleanUpChain() { return null; }
    boolean preload(net.minecraft.client.Minecraft minecraft) { return false; }
    boolean active() { return false; }
    PostChain chain() { return null; }
    void beginFrame() {}
    void importTargets(FrameGraphBuilder frame, PostChain.TargetBundle bundle) {}
    void configure(GameRenderer renderer, int fxaaLevel) {}
    void finish() {}
    void fail(RuntimeException error) {}
    void release() {}
}
