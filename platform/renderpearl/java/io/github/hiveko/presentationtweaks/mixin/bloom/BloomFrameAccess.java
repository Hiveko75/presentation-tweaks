package io.github.hiveko.presentationtweaks.mixin.bloom;

import java.util.List;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.MutableMesh;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import org.joml.Matrix4fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

// Fabric Renderer API adds the mesh to this state before we access it.
@Mixin(value = BlockModelRenderState.class, priority = 900)
public interface BloomFrameAccess {
    @Accessor(value = "mesh", remap = false) MutableMesh pt$mesh();
    @Accessor("modelParts") List<BlockStateModelPart> pt$parts();
    @Accessor("transformation") Matrix4fc pt$transform();
}
