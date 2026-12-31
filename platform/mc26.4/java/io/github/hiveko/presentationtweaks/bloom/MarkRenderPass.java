package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.GpuQueryPool;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.IndexType;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.Collection;
import java.util.function.Supplier;
import net.minecraft.client.renderer.oit.OitStage;
import org.lwjgl.PointerBuffer;

/**
 * The real pass for the glow layer's draws, and nothing for every other layer: particles are drawn a second time
 * through this, only for their marks (see {@link SeeThroughMarks}). A layer that is left out asks for the stage it
 * was drawn in a moment ago, so its pipeline is one that exists already.
 */
final class MarkRenderPass implements RenderPass {
    private final RenderPass pass;
    private boolean marks = false;

    MarkRenderPass(RenderPass pass) { this.pass = pass; }

    @Override public RenderPassLayout layout() { return pass.layout(); }

    @Override public RenderPassLayout.Subpass activeSubpass() {
        RenderPassLayout.Subpass last = pass.activeSubpass();
        return SeeThroughMarks.glowNext() ? last : last.renderPassLayout().subpass(OitStage.ACCUMULATE.subpass().index());
    }

    @Override public void setPipeline(CompiledRenderPipeline pipeline) {
        marks = SeeThroughMarks.takeGlow();
        if (marks) pass.setPipeline(pipeline);
    }

    // The bindings are the same names and buffers for every layer.
    @Override public void setUniform(String name, GpuTextureView view) { pass.setUniform(name, view); }
    @Override public void setUniform(String name, GpuTextureView view, GpuSampler sampler) { pass.setUniform(name, view, sampler); }
    @Override public void setUniform(String name, GpuBuffer buffer) { pass.setUniform(name, buffer); }
    @Override public void setUniform(String name, GpuBufferSlice slice) { pass.setUniform(name, slice); }
    @Override public void setVertexBuffer(int slot, GpuBufferSlice slice) { pass.setVertexBuffer(slot, slice); }
    @Override public void setIndexBuffer(GpuBuffer buffer, IndexType type) { pass.setIndexBuffer(buffer, type); }

    @Override public void pushConstants(ByteBuffer data) { if (marks) pass.pushConstants(data); }
    @Override public void drawIndexed(int count, int instances, int first, int vertex, int instance) {
        if (marks) pass.drawIndexed(count, instances, first, vertex, instance);
    }
    @Override public void multiDrawIndexed(IntBuffer draws, int a, int b, int c) { if (marks) pass.multiDrawIndexed(draws, a, b, c); }
    @Override public void multiDrawIndexed(PointerBuffer first, IntBuffer counts, IntBuffer vertices, int draws) {
        if (marks) pass.multiDrawIndexed(first, counts, vertices, draws);
    }
    @Override public void drawIndexedIndirect(GpuBufferSlice commands, int draws) { if (marks) pass.drawIndexedIndirect(commands, draws); }
    @Override public <T> void drawMultipleIndexed(Collection<Draw<T>> draws, Collection<String> uniforms, T argument) {
        if (marks) pass.drawMultipleIndexed(draws, uniforms, argument);
    }
    @Override public void draw(int count, int instances, int first, int instance) { if (marks) pass.draw(count, instances, first, instance); }
    @Override public void multiDraw(IntBuffer draws, int a, int b, int c) { if (marks) pass.multiDraw(draws, a, b, c); }
    @Override public void multiDraw(IntBuffer first, IntBuffer counts, int draws) { if (marks) pass.multiDraw(first, counts, draws); }
    @Override public void drawIndirect(GpuBufferSlice commands, int draws) { if (marks) pass.drawIndirect(commands, draws); }

    // The pass belongs to the game's last step: whoever draws particles neither ends it nor leaves a group open in it.
    @Override public void nextSubpass() { throw new IllegalStateException("Not in a particle draw"); }
    @Override public void close() { /* the game closes its own pass */ }
    @Override public void pushDebugGroup(Supplier<String> name) { /* an error must not leave a group open */ }
    @Override public void popDebugGroup() { /* none was opened */ }
    @Override public void writeTimestamp(GpuQueryPool pool, int index) { /* measured in the draw's own stages */ }
    @Override public void setViewport(int x, int y, int width, int height) { pass.setViewport(x, y, width, height); }
    @Override public void enableScissor(int x, int y, int width, int height) { pass.enableScissor(x, y, width, height); }
    @Override public void disableScissor() { pass.disableScissor(); }
}
