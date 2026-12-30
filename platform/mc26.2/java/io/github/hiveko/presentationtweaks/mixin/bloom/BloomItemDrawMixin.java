package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import io.github.hiveko.presentationtweaks.bloom.MarkDraws;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Bloom: a mark draw whose pipeline is not there is left out before it starts ({@link MarkDraws}). */
@Mixin(PreparedRenderType.class)
public abstract class BloomItemDrawMixin {
    @Shadow @Final private RenderPipeline pipeline;

    @WrapMethod(method = "drawFromBuffer(Lnet/minecraft/client/renderer/StagedVertexBuffer$ExecuteInfo;)V")
    private void pt$guard(StagedVertexBuffer.ExecuteInfo info, Operation<Void> original) {
        if (MarkDraws.allowed(this.pipeline)) original.call(info);
    }
}
