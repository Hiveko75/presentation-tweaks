package io.github.hiveko.presentationtweaks.mixin.msaa;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PolygonMode;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.Collection;
import java.util.Map;

/** The pipeline description's own constructor, to make a copy under another name. */
@Mixin(RenderPipeline.class)
public interface RenderPipelineInvoker {
    @Invoker("<init>")
    static RenderPipeline presentationTweaks$create(Identifier location, Map<ShaderType, Identifier> shaders,
            ShaderDefines shaderDefines, Collection<BindGroupLayout> bindGroupLayouts,
            ColorTargetState[] colorTargetStates, DepthStencilState depthStencilState, PolygonMode polygonMode,
            boolean cull, VertexFormat[] vertexFormats, PrimitiveTopology primitiveTopology, int pushConstantSize) {
        throw new AssertionError();
    }
}
