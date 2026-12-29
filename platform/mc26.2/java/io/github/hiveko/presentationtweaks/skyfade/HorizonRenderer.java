package io.github.hiveko.presentationtweaks.skyfade;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import java.util.Optional;
import java.util.OptionalDouble;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderPass;
import net.minecraft.client.renderer.RenderPipelines;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/** GPU pass for the horizon band and bowl. */
public final class HorizonRenderer {
    private static final HorizonMesh<GpuBuffer> MESH = new HorizonMesh<>();

    private HorizonRenderer() {}

    public static void draw(RenderTarget target, float sunAngle) {
        if (!SkyExtras.prepare()) return;
        try {
            MESH.prepare(HorizonRenderer::upload);
            Matrix4f base = RenderSystem.getModelViewMatrixCopy();
            try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Sky Fade horizon",
                    target.getColorTextureView(), Optional.empty(), target.getDepthTextureView(), OptionalDouble.empty())) {
                pass.setPipeline(RenderPipelines.SUNRISE_SUNSET);
                RenderSystem.bindDefaultUniforms(pass);
                MESH.draw(pass, base, HorizonRenderer::fans);
            }
        } catch (RuntimeException e) {
            SkyExtras.failed(e);
        }
    }

    private static void fans(RenderPass pass, GpuBuffer buffer, int count, int vertices, Matrix4f transform, Vector4f color) {
        GpuBufferSlice slice = RenderSystem.getDynamicUniforms().writeTransform(transform, color);
        pass.setUniform("DynamicTransforms", slice);
        pass.setVertexBuffer(0, buffer.slice());
        for (int i = 0; i < count; i++) {
            pass.draw(vertices, 1, i * vertices, 0);
        }
    }

    private static GpuBuffer upload(boolean band) {
        return HorizonBuffers.upload(band, bytes -> new BufferBuilder(bytes, PrimitiveTopology.TRIANGLE_FAN, DefaultVertexFormat.POSITION_COLOR),
                (name, data) -> RenderSystem.getDevice().createBuffer(() -> name, GpuBuffer.USAGE_VERTEX, data));
    }
}
