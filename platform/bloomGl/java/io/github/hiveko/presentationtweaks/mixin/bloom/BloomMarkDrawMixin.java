package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.MeshData;
import io.github.hiveko.presentationtweaks.bloom.MarkDraws;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;

/** Bloom: a mark draw whose pipeline is not there is left out before it starts ({@link MarkDraws}). */
@Mixin(RenderType.class)
public abstract class BloomMarkDrawMixin {
    @WrapMethod(method = "draw")
    private void pt$guard(MeshData mesh, Operation<Void> original) {
        if (MarkDraws.allowed(((RenderType) (Object) this).pipeline())) original.call(mesh);
        else mesh.close();
    }
}
