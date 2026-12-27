package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.material.Material;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.builder.ChunkMeshBufferBuilder;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexEncoder;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Lava. Fluids are not meshed by Sodium's BlockRenderer but by its fluid renderer, and they have no model a resource
 * pack could mark emissive, so {@link BloomQuadMixin} never sees them. Lava's quads get the "whole quad glows" bit
 * (0x80) here, and the other bit with it (0xC0 together), which no block quad has: that pair means lava. The fluid renderer hands its quads to the buffer with the material itself; for lava the buffer's other
 * method is called, the one that takes the material's bits as a number, which is all the first one does.
 */
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.DefaultFluidRenderer", remap = false)
public abstract class BloomFluidMixin {
    @Unique private boolean pt$lava;

    @Inject(method = "render", at = @At("HEAD"), require = 1)
    private void pt$fluid(CallbackInfo ci, @Local(argsOnly = true) FluidState fluid) {
        pt$lava = BloomPass.meshTagging() && fluid.is(FluidTags.LAVA);
    }

    @WrapOperation(method = "writeQuad", require = 1, at = @At(value = "INVOKE",
            target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/vertex/builder/ChunkMeshBufferBuilder;push([Lnet/caffeinemc/mods/sodium/client/render/chunk/vertex/format/ChunkVertexEncoder$Vertex;Lnet/caffeinemc/mods/sodium/client/render/chunk/terrain/material/Material;)V"))
    private void pt$markLava(ChunkMeshBufferBuilder buffer, ChunkVertexEncoder.Vertex[] vertices, Material material,
                             Operation<Void> original) {
        // both bits: a glowing quad (0x80) that is lava (with 0x40), which gets a marker range of its own in the terrain shader
        if (pt$lava && !material.isTranslucent()) buffer.push(vertices, material.bits() | 0xC0);
        else original.call(buffer, vertices, material);
    }
}
