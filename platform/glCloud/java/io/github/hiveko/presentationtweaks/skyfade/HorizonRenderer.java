package io.github.hiveko.presentationtweaks.skyfade;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import java.util.OptionalDouble;
import java.util.OptionalInt;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/** GPU pass for the horizon band and bowl. */
public final class HorizonRenderer {
    private static final HorizonMesh<GpuBuffer> MESH = new HorizonMesh<>();

    private HorizonRenderer() {}

    public static void draw(float sunAngle) {
        if (!SkyExtras.prepare()) return;
        try {
            MESH.prepare(HorizonRenderer::upload);
            Matrix4f base = new Matrix4f(RenderSystem.getModelViewMatrix());
            RenderTarget target = Minecraft.getInstance().getMainRenderTarget();
            // Minecraft 26.1.2 does not allow writing uniforms while a render pass is open ("Close the existing
            // render pass before performing additional commands"), so every transform is written first and the
            // pass only draws.
            List<Fan> fans = new ArrayList<>();
            MESH.draw(fans, base, HorizonRenderer::fans);
            try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Sky Fade horizon",
                    target.getColorTextureView(), OptionalInt.empty(), target.getDepthTextureView(), OptionalDouble.empty())) {
                pass.setPipeline(RenderPipelines.SUNRISE_SUNSET);
                RenderSystem.bindDefaultUniforms(pass);
                for (Fan fan : fans) {
                    pass.setUniform("DynamicTransforms", fan.transform());
                    pass.setVertexBuffer(0, fan.buffer());
                    for (int i = 0; i < fan.count(); i++) {
                        pass.draw(i * fan.vertices(), fan.vertices());
                    }
                }
            }
        } catch (RuntimeException e) {
            SkyExtras.failed(e);
        }
    }

    private record Fan(GpuBuffer buffer, int count, int vertices, GpuBufferSlice transform) {}

    private static void fans(List<Fan> fans, GpuBuffer buffer, int count, int vertices, Matrix4f transform, Vector4f color) {
        GpuBufferSlice slice = RenderSystem.getDynamicUniforms().writeTransform(transform, color, new Vector3f(), new Matrix4f());
        fans.add(new Fan(buffer, count, vertices, slice));
    }

    private static GpuBuffer upload(boolean band) {
        return HorizonBuffers.upload(band, bytes -> new BufferBuilder(bytes, VertexFormat.Mode.TRIANGLE_FAN, DefaultVertexFormat.POSITION_COLOR),
                (name, data) -> RenderSystem.getDevice().createBuffer(() -> name, GpuBuffer.USAGE_VERTEX, data));
    }
}
